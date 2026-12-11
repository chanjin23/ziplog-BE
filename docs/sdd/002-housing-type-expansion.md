# SDD-002. DB 재설계 — 주거 유형 확장 (아파트 + 빌라 + 오피스텔)

| 항목 | 내용 |
|---|---|
| 상태 | 구현 완료 (V14~V20, 2026-12-11). raw → core 적재 검증은 SDD-003 2단계(정제) 구현 때 |
| 작성일 | 2026-12-11 |
| 범위 | 빌라(연립다세대)·오피스텔 매매·전월세를 더하기 위한 raw·core·mart 스키마와 Flyway V14~ 계획 |
| 스택 | PostgreSQL 17, Flyway 12 (`ziplog-db`), migrate 실행은 `ziplog-batch` (SDD-006) |
| 상위 문서 | 요구사항 `docs/PRD.md` §7·§8, 화면 API `docs/API.md` §2·§8, 기존 설계 `docs/sdd/001-db-modeling.md` |

> SDD-001 의 raw 원칙(D1~D7, D10~D16, D18, D19, D22), 법정동, `collect_job`, raw 보존 정책은 **그대로** 따른다.
> SDD-001 의 아파트 전용 core·mart 결정(D8, D9, D17, D20, D21, §5.5~§5.9)은 이 문서가 **대체**한다.

---

## 1. 목표 / 비목표

### 목표
- 국토교통부 실거래 API 를 **2개에서 6개로** 늘린다 (아파트·연립다세대·오피스텔 × 매매·전월세, PRD §8)
- 화면 API 의 **주거 유형 다중 선택**(`house=apt,villa,officetel`)을 테이블 하나로 집계할 수 있게 core 를 **유형 통합** 구조로 바꾼다
- 화면 API 가 쓰는 건물 식별자 `buildingId` 를 유형과 무관한 **한 id 공간**으로 만든다 (API-O1 해소)
- 기존 V1~V13 은 고치지 않고 **V14 부터 추가**한다

### 비목표 (이번 SDD 범위 밖)
- 재수집 요청 테이블, 정기 수집 주기·범위, Job/Step 구성 → **SDD-003 수집 파이프라인** (TRD §1.5, API-O13)
- 집계용 mart → 실데이터 적재 후 API-O4 측정 결과로 결정 (D9)
- 크기(r1~r3)·보증금(d1~d3) 구간 경계 확정 → 적재 후 분포 분석 (PRD P-O3)
- 마이그레이션 구현과 실측 적재 → 이 문서 리뷰 후 별도 작업 (§9)

---

## 2. 데이터 소스

### 2.1 API 6종

| api_type | 데이터 | 데이터셋 | 호출 경로 (`https://apis.data.go.kr/1613000/…`) | `.env` 키 |
|---|---|---|---|---|
| `APT_TRADE` | 아파트 매매 | 15126469 | `RTMSDataSvcAptTrade/getRTMSDataSvcAptTrade` | `DATA_GO_KR_APT_BRG_SERVICE_KEY` |
| `APT_RENT` | 아파트 전월세 | 15126474 | `RTMSDataSvcAptRent/getRTMSDataSvcAptRent` | `DATA_GO_KR_APT_RENT_SERVICE_KEY` |
| `RH_TRADE` | 연립다세대 매매 | 15126467 | `RTMSDataSvcRHTrade2/getRTMSDataSvcRHTrade2` ⚠️ | `DATA_GO_KR_RH_TRADE_SERVICE_KEY` |
| `RH_RENT` | 연립다세대 전월세 | 15126473 | `RTMSDataSvcRHRent/getRTMSDataSvcRHRent` | `DATA_GO_KR_RH_RENT_SERVICE_KEY` |
| `OFFI_TRADE` | 오피스텔 매매 | 15126464 | `RTMSDataSvcOffiTrade/getRTMSDataSvcOffiTrade` | `DATA_GO_KR_OFFI_TRADE_SERVICE_KEY` |
| `OFFI_RENT` | 오피스텔 전월세 | 15126475 | `RTMSDataSvcOffiRent/getRTMSDataSvcOffiRent` | `DATA_GO_KR_OFFI_RENT_SERVICE_KEY` |

- 요청 파라미터·응답 형식·인코딩 키 규칙·공백 한 칸·콤마 금액은 아파트와 같다 (SDD-001 §2)
- ⚠️ 연립다세대 매매만 경로 끝에 **`2`** 가 붙는다. `RTMSDataSvcRHTrade/getRTMSDataSvcRHTrade` 는 `403 Forbidden`

> 실측 메모 (2026-12-11, 강남구 11680 / 2024-10, 신규 4종 각 1회 + 경로 확인 1회)
>
> | api_type | totalCount | 필드 수 |
> |---|---|---|
> | `RH_TRADE` | 44 | 20 |
> | `RH_RENT` | 581 | 18 |
> | `OFFI_TRADE` | 86 | 18 |
> | `OFFI_RENT` | 289 | 18 |
>
> - 4종 모두 `resultCode=000`
> - 4종 모두 **건물 일련번호(`aptSeq`)·도로명이 없다** → 건물은 자연키로만 식별 (D5)
> - 빌라 이름(`mhouseNm`)에 지번이 섞인 값이 있다: `논현동187-7,8`, `그레이스빌(774-15)` (O1)
> - 오피스텔 전용면적에 소수 셋째 자리 값이 있다: `22.001` (O4)

### 2.2 아파트와의 필드 차이

| API 필드 | 의미 | APT 매매 | APT 전월세 | RH 매매 | RH 전월세 | OFFI 매매 | OFFI 전월세 |
|---|---|---|---|---|---|---|---|
| 건물명 | | `aptNm` | `aptNm` | `mhouseNm` | `mhouseNm` | `offiNm` | `offiNm` |
| `houseType` | 다세대 / 연립 / 연립다세대 | | | O | O | | |
| `landAr` | 대지권면적(㎡) | | | O | | | |
| `sggNm` | 시군구명 | | | | | O | O |
| `aptSeq` | 단지 일련번호 | | O | | | | |
| `aptDong` | 동 | O | | | | | |
| `rgstDate` | 등기일자 | O | | O | | | |
| `landLeaseholdGbn` | 토지임대부 | O | | | | | |
| `roadnm*` 7개 | 도로명 | | O | | | | |

- 그 밖의 필드(계약일, 금액, 전용면적, 층, 건축년도, 해제 여부, 거래유형, 매도·매수자, 계약기간·구분, 갱신요구권, 종전 보증금·월세)는 이름·형식이 아파트와 같다
- 실측 `houseType` 분포: 매매 다세대 34 / 연립 9 / 연립다세대 1, 전월세 다세대 526 / 연립 51 / 연립다세대 4
- 실측 계약구분 공백: 빌라 전월세 10/581 (1.7%), 오피스텔 전월세 4/289 (1.4%). 아파트는 4.5% (SDD-001 §5.7)

### 2.3 샘플 측정 (구현 시, 2026-12-11)

강남(11680)·송파(11710) 2024-10 신규 4종을 V16·V17 raw 테이블에 적재해 측정했다. 호출 9회(송파 빌라 전월세 2페이지). 측정 후 행은 지웠다.

| api_type | 강남 | 송파 | `bjd_cd` 매칭 |
|---|---|---|---|
| `RH_TRADE` | 44 | 153 | 197 / 197 (100%) |
| `RH_RENT` | 581 | 1,516 | 2,097 / 2,097 (100%) |
| `OFFI_TRADE` | 86 | 46 | 132 / 132 (100%) |
| `OFFI_RENT` | 289 | 606 | 895 / 895 (100%) |

- 모든 단위 `loaded_count = total_count`. 지번 공백 0건
- 같은 `(구, 동, 지번)` 에 이름이 둘 이상인 곳: **0곳** (빌라 1,771곳, 오피스텔 197곳). 빌라 이름 1,700개 중 693개에 지번·괄호가 들어 있지만 원천이 그 값을 건물명으로 쓴다 (O1)
- 같은 달 매매 건물 중 전월세와 자연키가 같은 비율: 빌라 21.2% (31/146), 오피스텔 62.2% (46/74)
- 전용면적 소수 셋째 자리 이상: 오피스텔 매매 30/132, 빌라 매매 4/197, 빌라 전월세 42/2,097, 오피스텔 전월세 0 (O4)
- 계약구분 공백: 빌라 전월세 16/2,097 (0.76%), 오피스텔 전월세 26/895 (2.91%)

---

## 3. 설계 결정

| ID | 결정 | 근거 |
|---|---|---|
| D1 | raw 는 **API 마다 테이블 하나**를 유지한다. 신규 4개 테이블: `raw.molit_rh_trade_raw`, `raw.molit_rh_rent_raw`, `raw.molit_offi_trade_raw`, `raw.molit_offi_rent_raw` | SDD-001 D3·D22. 원본은 API 필드 1:1 로 보존한다. 이름은 공공 API 서비스명(`RTMSDataSvcRH*`, `Offi*`)·`.env` 키와 맞춘다 |
| D2 | `raw.collect_job.api_type` 코드를 6개로 늘린다: `APT_TRADE`, `APT_RENT`, `RH_TRADE`, `RH_RENT`, `OFFI_TRADE`, `OFFI_RENT` | 수집 단위 `(api_type, lawd_cd, deal_ymd)` 는 그대로. 배치 실행 API 의 `dataTypes` 코드도 이 값을 쓴다 (API16) |
| D3 | core 는 **유형 통합**: `core.building`, `core.trade`, `core.rent` 3개. 모두 `house_type` 컬럼을 가진다 | 화면 API 는 유형 다중 선택을 섞어 중위값을 낸다. 테이블 하나 + `house_type IN (…)` 이면 UNION 없이 집계되고 `buildingId` 가 겹치지 않는다 (API-O1) |
| D4 | 코드값은 **대문자 영문 + CHECK**. `house_type IN ('APT','VILLA','OFFICETEL')`, `contract_type IN ('NEW','RENEWAL')` (원천 공백이면 NULL). API 응답은 소문자(`apt`, `villa`, `new`)로 바꿔 내보낸다 | `rent_type`(`JEONSE`/`WOLSE`)·`api_type` 과 같은 형식. 화면 코드 변환은 API 의 몫이다 (API8) |
| D5 | 건물 자연키는 **`(house_type, sgg_cd, umd_nm, jibun, building_nm)`** | SDD-001 D8 에 유형을 더한 것. 주상복합처럼 같은 지번·이름이 아파트와 오피스텔로 함께 나와도 **다른 건물 행**이 된다. 화면은 건물마다 `houseType` 이 하나다 |
| D6 | 유형 전용 필드는 **기존 아파트 컬럼만** core 에 nullable 로 남긴다 (`apt_seq`, `road_nm`, `apt_dong`, `is_land_leasehold`). 빌라 `houseType`·`landAr`, 오피스텔 `sggNm` 은 **raw 에만** 둔다 | 화면에서 쓰지 않는다. raw 가 원본을 보존하므로 필요해지면 core 에 컬럼을 더하고 다시 적재하면 된다 |
| D7 | core 에 **구간 컬럼을 두지 않는다** (기존 `area_band` 포함). 크기·보증금 구간은 조회 시점에 설정값으로 판정한다 | API.md §8. 구간을 저장하면 설정 변경(5.2) 때마다 재계산이 필요하다 (API-O12) |
| D8 | `core.trade`·`core.rent` 인덱스는 **`(sgg_cd, deal_date)`, `(bjd_cd, deal_date)`, `(building_id, deal_date)`** 3개. `house_type`·면적·보증금은 범위 안에서 거르는 조건으로 둔다 | 화면 조회가 구(4.3·4.4) / 동(4.5~4.8·4.12) / 건물(4.9~4.11) 단위다. 실데이터 적재 후 API-O4 측정에서 느리면 추가한다 |
| D9 | MVP 에는 **mart 테이블을 두지 않는다.** 기존 아파트 mart 6개는 DROP 한다. `mart` 스키마는 남긴다 | 기존 mart 는 화면 필터 축(유형·크기·신규/갱신·보증금 구간·6/12개월 중위값)을 담지 못해 화면에서 쓰이지 않는다. 화면 API 는 core 를 직접 집계한다 (API11). 쓰지 않는 테이블을 배치가 계속 채울 이유가 없다 |
| D10 | 마이그레이션은 **V14 부터 추가**한다. V14 에서 mart 6개와 `core.apt_complex/apt_trade/apt_rent` 를 **DROP**, 통합 core 를 새로 만든다. 기존 core 데이터는 옮기지 않고 raw 에서 다시 적재한다 | 커밋된 마이그레이션은 고치지 않는다 (CLAUDE.md). 배포된 DB 가 없고 core 는 raw 에서 다시 만들 수 있다 (SDD-001 D1). RENAME/ALTER 로 이관하면 보존할 것 없이 비용만 든다 |
| D11 | core 교체 단위는 `(house_type, sgg_cd, deal_date 월 범위)` 다. 수집 단위의 `api_type` 이 `house_type` 과 대상 테이블을 정한다 (§6) | SDD-001 D5 와 같은 delete→insert 교체. 통합 테이블이라 `house_type` 조건이 없으면 다른 유형의 같은 구·월이 함께 지워진다 |
| D12 | `core.trade`·`core.rent` 에 `house_type` 을 **건물과 중복으로** 둔다 | 화면 집계마다 `building` 조인 없이 유형으로 거른다. 교체 단위 조건(D11)에도 쓴다. 값은 적재 시 `api_type` 에서 정해져 건물과 어긋나지 않는다 |

---

## 4. ERD

> 실제 DB(V20)에서 생성한 전체 ERD(모든 컬럼·설명)는 [docs/erd](../erd/README.md). 아래는 요약도.

```mermaid
erDiagram
    LEGAL_DONG ||--o| REGION : "bjd_cd"
    REGION ||--o{ COLLECT_JOB : "lawd_cd"
    COLLECT_JOB ||--o{ MOLIT_APT_TRADE_RAW : "APT_TRADE"
    COLLECT_JOB ||--o{ MOLIT_APT_RENT_RAW : "APT_RENT"
    COLLECT_JOB ||--o{ MOLIT_RH_TRADE_RAW : "RH_TRADE"
    COLLECT_JOB ||--o{ MOLIT_RH_RENT_RAW : "RH_RENT"
    COLLECT_JOB ||--o{ MOLIT_OFFI_TRADE_RAW : "OFFI_TRADE"
    COLLECT_JOB ||--o{ MOLIT_OFFI_RENT_RAW : "OFFI_RENT"
    REGION ||--o{ BUILDING : "sgg_cd"
    LEGAL_DONG ||--o{ BUILDING : "bjd_cd"
    BUILDING ||--o{ TRADE : "building_id"
    BUILDING ||--o{ RENT : "building_id"
    LEGAL_DONG ||--o{ TRADE : "bjd_cd"
    LEGAL_DONG ||--o{ RENT : "bjd_cd"

    BUILDING {
        bigint building_id PK
        varchar house_type "APT/VILLA/OFFICETEL"
        varchar sgg_cd FK
        varchar umd_nm
        varchar bjd_cd FK "nullable"
        varchar jibun
        varchar building_nm
        varchar apt_seq "APT, nullable unique"
    }
    TRADE {
        bigint trade_id PK
        bigint building_id FK
        varchar house_type
        varchar bjd_cd FK "nullable"
        date deal_date
        bigint deal_amount
        numeric exclu_use_ar
        boolean is_canceled
    }
    RENT {
        bigint rent_id PK
        bigint building_id FK
        varchar house_type
        varchar bjd_cd FK "nullable"
        date deal_date
        varchar rent_type
        bigint deposit
        bigint monthly_rent
        varchar contract_type "NEW/RENEWAL"
    }
```

`core.legal_dong`, `core.region`, `raw.collect_job`, 아파트 raw 2개는 SDD-001 §5.0~§5.4 그대로다.

---

## 5. 테이블 명세

### 5.1 `raw.collect_job` — 변경

| 컬럼 | 변경 |
|---|---|
| api_type | CHECK 를 `IN ('APT_TRADE','APT_RENT','RH_TRADE','RH_RENT','OFFI_TRADE','OFFI_RENT')` 로 바꾼다. 주석도 갱신 |

나머지 컬럼·인덱스·규칙은 SDD-001 §5.2 그대로다.

### 5.2 신규 raw 4개

공통 메타 컬럼 `raw_id, collect_job_id, item_no, collected_at`, 제약 `UNIQUE (collect_job_id, item_no)` 하나, 인덱스 원칙은 SDD-001 §5.3 과 같다. API 필드 컬럼은 전부 길이 없는 `VARCHAR`, NULL 허용, 받은 값 그대로 둔다.

| 테이블 | API 필드 컬럼 (snake_case) |
|---|---|
| `raw.molit_rh_trade_raw` (20) | `sgg_cd, umd_nm, mhouse_nm, jibun, house_type, build_year, deal_year, deal_month, deal_day, deal_amount, exclu_use_ar, land_ar, floor, dealing_gbn, estate_agent_sgg_nm, rgst_date, cdeal_type, cdeal_day, sler_gbn, buyer_gbn` |
| `raw.molit_rh_rent_raw` (18) | `sgg_cd, umd_nm, mhouse_nm, jibun, house_type, build_year, deal_year, deal_month, deal_day, deposit, monthly_rent, exclu_use_ar, floor, contract_term, contract_type, use_rr_right, pre_deposit, pre_monthly_rent` |
| `raw.molit_offi_trade_raw` (18) | `sgg_cd, sgg_nm, umd_nm, offi_nm, jibun, build_year, deal_year, deal_month, deal_day, deal_amount, exclu_use_ar, floor, dealing_gbn, estate_agent_sgg_nm, cdeal_type, cdeal_day, sler_gbn, buyer_gbn` |
| `raw.molit_offi_rent_raw` (18) | `sgg_cd, sgg_nm, umd_nm, offi_nm, jibun, build_year, deal_year, deal_month, deal_day, deposit, monthly_rent, exclu_use_ar, floor, contract_term, contract_type, use_rr_right, pre_deposit, pre_monthly_rent` |

- raw 의 `house_type` 은 API `houseType` 원문(다세대/연립/연립다세대)이다. core 의 `house_type`(`VILLA`)과 뜻이 다르다
- 한글 주석은 `[API필드명] 의미` 형식 (SDD-001 D19)

### 5.3 `core.building` — 건물 마스터 (`core.apt_complex` 대체)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| building_id | BIGINT IDENTITY | PK | API `buildingId` |
| house_type | VARCHAR(10) | NOT NULL, CHECK IN ('APT','VILLA','OFFICETEL') | `api_type` 접두어로 정한다 (§6) |
| sgg_cd | VARCHAR(5) | NOT NULL, FK → core.region | |
| umd_nm | VARCHAR(50) | NOT NULL | trim |
| bjd_cd | VARCHAR(10) | FK → core.legal_dong, NULL 허용 | `(sgg_cd, umd_nm)` 매칭, 실패 시 NULL (SDD-001 D17 과 같은 규칙) |
| jibun | VARCHAR(50) | NOT NULL | 공백이면 `''` |
| building_nm | VARCHAR(100) | NOT NULL | `aptNm` / `mhouseNm` / `offiNm` 을 trim |
| apt_seq | VARCHAR(20) | UNIQUE, NULL 허용 | APT 전월세에서만 채운다 (SDD-001 §5.7 규칙 그대로) |
| build_year | SMALLINT | | 최초 관측값 |
| road_nm | VARCHAR(100) | | APT 전월세에서만 채운다 |
| first_seen_ym | VARCHAR(6) | NOT NULL | |
| last_seen_ym | VARCHAR(6) | NOT NULL | |
| created_at / updated_at | TIMESTAMPTZ | NOT NULL | |

- 제약: `UNIQUE (house_type, sgg_cd, umd_nm, jibun, building_nm)` (D5)
- 인덱스: `ix_building_bjd (bjd_cd)` — 동의 건물 목록(4.8)
- 생성 규칙: core 적재 시 자연키로 찾고 없으면 insert. 매매·전월세가 같은 자연키면 한 건물 행을 쓴다

### 5.4 `core.trade` — 매매 정제 (`core.apt_trade` 대체)

| 컬럼 | 타입 | 제약 | 변환 규칙 (raw → core) |
|---|---|---|---|
| trade_id | BIGINT IDENTITY | PK | |
| building_id | BIGINT | NOT NULL, FK → core.building | 자연키 매칭 |
| house_type | VARCHAR(10) | NOT NULL, CHECK | `api_type` 에서 (D12) |
| sgg_cd | VARCHAR(5) | NOT NULL | |
| umd_nm | VARCHAR(50) | NOT NULL | trim |
| bjd_cd | VARCHAR(10) | FK → core.legal_dong, NULL 허용 | |
| deal_ym | VARCHAR(6) | NOT NULL | 수집 단위 DEAL_YMD |
| deal_date | DATE | NOT NULL | dealYear+dealMonth+dealDay |
| deal_amount | BIGINT | NOT NULL | 콤마 제거, 만원 |
| exclu_use_ar | NUMERIC(8,2) | NOT NULL | O4 참고 |
| floor | SMALLINT | | |
| build_year | SMALLINT | | |
| dealing_gbn | VARCHAR(10) | | 공백 → NULL |
| sler_gbn / buyer_gbn | VARCHAR(10) | | |
| estate_agent_sgg_nm | VARCHAR(200) | | |
| rgst_date | DATE | | APT·VILLA 만. `yy.MM.dd` → 20yy |
| is_canceled | BOOLEAN | NOT NULL | `cdealType = 'O'` |
| cancel_date | DATE | | `cdealDay` |
| apt_dong | VARCHAR(20) | | APT 만. 공백 → NULL |
| is_land_leasehold | BOOLEAN | | APT 만 (`landLeaseholdGbn = 'Y'`). 다른 유형은 NULL |
| collect_job_id | BIGINT | NOT NULL | 출처 job |
| raw_id | BIGINT | NOT NULL | 출처 행. 어느 raw 테이블인지는 job 의 `api_type` 으로 안다 (FK 미설정) |
| loaded_at | TIMESTAMPTZ | NOT NULL DEFAULT now() | |

- 인덱스: `ix_trade_sgg_date (sgg_cd, deal_date)`, `ix_trade_bjd_date (bjd_cd, deal_date)`, `ix_trade_building_date (building_id, deal_date)` (D8)
- SDD-001 대비 빠진 컬럼: `complex_id`(→ `building_id`), `area_band`(D7)
- 변환 실패 행은 core 에 넣지 않고 배치 skip 로그로 남긴다 (SDD-001 §5.6)

### 5.5 `core.rent` — 전월세 정제 (`core.apt_rent` 대체)

공통 컬럼(`rent_id`, `building_id`, `house_type`, `sgg_cd`, `umd_nm`, `bjd_cd`, `deal_ym`, `deal_date`, `exclu_use_ar`, `floor`, `build_year`, `collect_job_id`, `raw_id`, `loaded_at`)은 5.4 와 같다. 전월세 고유 컬럼:

| 컬럼 | 타입 | 제약 | 변환 규칙 (raw → core) |
|---|---|---|---|
| rent_type | VARCHAR(10) | NOT NULL, CHECK IN ('JEONSE','WOLSE') | `monthlyRent = 0` → JEONSE |
| deposit | BIGINT | NOT NULL | 콤마 제거, 만원 |
| monthly_rent | BIGINT | NOT NULL | 콤마 제거, 만원 |
| contract_type | VARCHAR(10) | CHECK IN ('NEW','RENEWAL') | `신규` → NEW, `갱신` → RENEWAL, 공백 → NULL (D4, O2) |
| contract_start_ym / contract_end_ym | VARCHAR(6) | | `contractTerm` 파싱 (SDD-001 §5.7 그대로) |
| is_rr_right_used | BOOLEAN | | SDD-001 §5.7 그대로 |
| pre_deposit / pre_monthly_rent | BIGINT | | 공백 → NULL |

- 인덱스: `ix_rent_sgg_date`, `ix_rent_bjd_date`, `ix_rent_building_date` (D8)

### 5.6 mart

없음 (D9). V14 에서 아래 6개를 DROP 한다.

`mart.trade_monthly_sgg`, `mart.trade_monthly_umd`, `mart.trade_monthly_complex`, `mart.rent_monthly_sgg`, `mart.rent_monthly_umd`, `mart.rent_monthly_complex`

---

## 6. 데이터 흐름

`api_type` 하나가 raw 테이블, core 대상 테이블, `house_type` 을 정한다.

| api_type | raw | core | house_type | 건물명 필드 |
|---|---|---|---|---|
| `APT_TRADE` | `molit_apt_trade_raw` | `trade` | `APT` | `apt_nm` |
| `APT_RENT` | `molit_apt_rent_raw` | `rent` | `APT` | `apt_nm` |
| `RH_TRADE` | `molit_rh_trade_raw` | `trade` | `VILLA` | `mhouse_nm` |
| `RH_RENT` | `molit_rh_rent_raw` | `rent` | `VILLA` | `mhouse_nm` |
| `OFFI_TRADE` | `molit_offi_trade_raw` | `trade` | `OFFICETEL` | `offi_nm` |
| `OFFI_RENT` | `molit_offi_rent_raw` | `rent` | `OFFICETEL` | `offi_nm` |

```
[API 6종] ──수집──▶ raw.collect_job (api_type 6종)
                    raw.molit_{apt|rh|offi}_{trade|rent}_raw (append)
                          │  status=SUCCESS AND core_applied_at IS NULL
                          ▼
          단위의 "최신 SUCCESS job" 인 경우에만:
            DELETE core.{trade|rent}
             WHERE house_type=? AND sgg_cd=? AND deal_date >= 월초 AND deal_date < 익월초
            INSERT … FROM raw.molit_…_raw WHERE collect_job_id=?
            (core.building 자연키 upsert)
          collect_job.core_applied_at = now()
                          │
                          ▼
          (mart 없음. 화면 API 가 core 를 직접 집계 + 기준일 캐시)
```

- 해제 거래 `is_canceled`, 단위별 최신 SUCCESS job, 중복 제거 안 함, raw 보존 정책은 SDD-001 D4~D7·§7 그대로
- Job/Step 구성, 정기 수집 범위, 재수집 요청 → SDD-003

---

## 7. Flyway 마이그레이션 계획

위치: `ziplog-db/src/main/resources/db/migration`. V1~V13 은 고치지 않는다.

| 버전 | 파일 | 내용 |
|---|---|---|
| V14 | `V14__drop_apt_mart_and_core.sql` | mart 6개 DROP, `core.apt_trade`·`core.apt_rent`·`core.apt_complex` DROP. `raw.collect_job.core_applied_at = NULL` 로 되돌려 다음 배치가 raw 에서 core 를 다시 적재하게 한다 |
| V15 | `V15__alter_collect_job_api_type.sql` | `api_type` CHECK 6종, 주석 갱신 |
| V16 | `V16__create_molit_rh_raw.sql` | `raw.molit_rh_trade_raw`, `raw.molit_rh_rent_raw` |
| V17 | `V17__create_molit_offi_raw.sql` | `raw.molit_offi_trade_raw`, `raw.molit_offi_rent_raw` |
| V18 | `V18__create_building.sql` | `core.building` |
| V19 | `V19__create_trade.sql` | `core.trade` |
| V20 | `V20__create_rent.sql` | `core.rent` |

- 모든 테이블·컬럼에 한글 `COMMENT` (파일 하단 `-- ===== 한글 주석 =====`)
- 같은 작업에서 SDD-001 표시, `python scripts/gen_erd.py` 로 ERD 재생성, `CLAUDE.md` 데이터 구조 표 갱신

---

## 8. 수용 기준 (구현 시 확인)

- [x] 빈 DB 에서 V1~V20 이 순서대로 적용된다 (임시 DB 에서 `:ziplog-api:test`, 20개 성공). V13 까지 적용된 로컬 DB 에도 V14~V20 이 적용된다 (`:ziplog-batch:bootRun`)
- [x] `mart` 스키마에 테이블이 없고, `core` 에는 `legal_dong, region, building, trade, rent` 만 있다
- [x] 모든 신규 테이블·컬럼에 한글 주석이 있다 (raw·core 전체 누락 0)
- [ ] 강남·송파 2024-10 의 6종을 raw → core 로 적재하면 raw 건수와 core 건수(변환 실패 제외)가 같다 → **SDD-003 2단계(정제) 구현 때 확인**. raw 적재는 신규 4종 확인 (§2.3)
- [x] 같은 단위의 빌라를 다시 수집해 core 에 반영해도 같은 구·월의 아파트·오피스텔 행은 바뀌지 않는다 (D11) — SQL 로 세 유형 행을 넣고 `house_type` 조건 교체 DELETE 로 확인 (롤백). 정제 코드에서 다시 확인
- [x] 같은 지번·이름의 아파트·오피스텔 거래가 서로 다른 `building_id` 로 들어간다 (D5). 같은 자연키 중복, 잘못된 `house_type`·`contract_type`·`api_type` 은 거절된다
- [x] 신규 4종의 `bjd_cd` 매칭률과 빌라의 "같은 지번 다른 이름" 건수를 측정해 이 문서에 적는다 (§2.3)
- [x] `./gradlew clean build` 통과. 동·건물 조회가 `ix_trade_bjd_date`·`ix_rent_building_date` 를 탄다 (EXPLAIN)

---

## 9. 다른 문서 반영

| 문서 | 반영 내용 | 시점 |
|---|---|---|
| `docs/sdd/README.md` | 002 행 추가, 해야 할 일 갱신 | 이 문서와 함께 |
| `docs/sdd/001-db-modeling.md` | 머리글과 D8·D9·D17·D20·D21, §5.5~§5.9 에 "SDD-002 로 대체" 표시. 내용은 V1~V13 기록으로 둔다 | 이 문서와 함께 |
| `docs/PRD.md` §9·§11·P-O1 | 옛 SDD 번호 정정, P-O1 실측 완료 표시 | 이 문서와 함께 |
| `docs/TRD.md` §1.5·A13 | 재수집 요청 테이블·정기 수집 → SDD-003, 인증키 이름 6종 | 이 문서와 함께 |
| `docs/API.md` §6.1·§8·API-O1·API-O13 | 옛 SDD 번호 정정, API-O1 해소(D3·D5) | 이 문서와 함께 |
| `CLAUDE.md` 데이터 구조 표·공공데이터 API 주의점 | 통합 core, mart 없음, 신규 API 경로 | 반영 (구현 시) |
| `docs/erd` | 재생성. `gen_erd.py` 는 README.md 만 만든다 (`.mmd` 삭제) | 반영 (구현 시) |

---

## 10. 열린 이슈

| ID | 이슈 | 현재 | 해소 시점 |
|---|---|---|---|
| O1 | 빌라 이름(`mhouseNm`) 표기가 흔들리면 같은 건물이 여러 행으로 쪼개진다. 실측에 `논현동187-7,8`, `그레이스빌(774-15)` 처럼 지번이 섞인 이름이 있다 | 자연키 그대로 적재 (D5). 샘플(강남·송파 한 달)에서 같은 지번 다른 이름 **0곳** (§2.3) | 백필(36개월) 후 같은 측정을 다시 한다. 달이 바뀌며 이름이 흔들리면 정규화 규칙 검토 |
| O2 | `contract_type` 공백(아파트 4.5%, 빌라 0.8~1.7%, 오피스텔 1.4~2.9%, §2.3)을 `renew` 미포함 조회에 넣을지 | NULL 로 적재. 조회 규칙은 미정 | API-O3·PRD P-O2 와 함께. 적재 후 연도별 NULL 비율 확인 |
| O3 | 빌라·오피스텔 API 의 제공 시작월 | 미측정 (아파트 매매 2006-01, 전월세 2011-01) | SDD-003 백필 범위를 정할 때 몇 번의 호출로 측정 |
| O4 | 오피스텔 전용면적이 소수 셋째 자리(`22.001`)로 온다. core 는 `NUMERIC(8,2)` (SDD-001 D12) | **결정 (2026-12-11): `NUMERIC(8,2)` 유지, 둘째 자리 반올림.** 빌라에도 셋째 자리 값이 있다 (§2.3). 원문은 raw 에 남는다 | 종결 |
| O5 | 신규 4종의 `(sgg_cd, umd_nm)` → `bjd_cd` 매칭률 | **100%** (강남·송파 2024-10, 3,321행, §2.3) | 종결. 옛 동 이름은 SDD-001 O5 와 함께 |
| O6 | 2000년대 데이터의 필드 구성·공백 패턴 (SDD-001 O3 확장) | raw 는 전부 VARCHAR 라 적재에는 영향 없음 | SDD-003 백필 때 연도별 샘플 확인 |
| O7 | core 직접 집계 성능 (API-O4) | 인덱스 3개 (D8) | 실데이터 적재 후 4.2·4.3·4.12 p95 측정 |
