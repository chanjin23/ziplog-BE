# ziplog ERD — SDD-002 적용 후 (설계안, V20 기준)

> **설계 단계에서 직접 작성한 ERD**다. 아직 DB 에 적용되지 않았다. 근거는 [SDD-002](../sdd/002-housing-type-expansion.md) §3~§7.
> V14~V20 을 구현하면 `python scripts/gen_erd.py` 로 [README.md](README.md) 가 실제 DB 기준으로 다시 생성되고, 이 문서는 그때 삭제한다.
> 지금 DB(V13)의 ERD 는 [README.md](README.md).

## 범례
- **실선** (`──`): 실제 FK 제약
- **점선** (`┄┄`): 논리 참조 (FK 미설정). raw → core 는 출처 추적용 `raw_id`
- `PK` 기본키 / `FK` 외래키 / `UK` 유니크
- Spring Batch 메타 테이블(`public.batch_*`)과 `flyway_schema_history` 는 제외
- `mart` 스키마는 남지만 테이블이 없어 그리지 않는다 (SDD-002 D9)

## 지금(V13) 대비 변경

| 구분 | 테이블 | 변경 | 마이그레이션 |
|---|---|---|---|
| 원천 | `raw.collect_job` | `api_type` CHECK 2종 → 6종 | V15 |
| 원천 | `raw.molit_rh_trade_raw`, `raw.molit_rh_rent_raw` | **신규** (연립다세대) | V16 |
| 원천 | `raw.molit_offi_trade_raw`, `raw.molit_offi_rent_raw` | **신규** (오피스텔) | V17 |
| 정제 | `core.apt_complex` → `core.building` | DROP 후 신규. `house_type` 추가, `complex_id` → `building_id`, `apt_nm` → `building_nm` | V14, V18 |
| 정제 | `core.apt_trade` → `core.trade` | DROP 후 신규. `house_type` 추가, `area_band` 삭제, `is_land_leasehold` NULL 허용 | V14, V19 |
| 정제 | `core.apt_rent` → `core.rent` | DROP 후 신규. `house_type` 추가, `area_band` 삭제, `contract_type` 값 `NEW`/`RENEWAL` | V14, V20 |
| 집계 | `mart.*_monthly_*` 6개 | **DROP** | V14 |
| — | `core.legal_dong`, `core.region`, 아파트 raw 2개 | 변경 없음 | — |

## 테이블 목록

| 계층 | 테이블 | 컬럼 수 | 설명 |
|---|---|---|---|
| 원천 | `raw.collect_job` | 15 | 수집 단위 로그. 단위 = (API 종류 6종, 시군구, 계약년월), 1 job = 1 스냅샷 |
| 원천 | `raw.molit_apt_trade_raw` | 24 | 아파트 매매 원본 (RTMSDataSvcAptTrade) |
| 원천 | `raw.molit_apt_rent_raw` | 29 | 아파트 전월세 원본 (RTMSDataSvcAptRent) |
| 원천 | `raw.molit_rh_trade_raw` | 24 | 연립다세대 매매 원본 (RTMSDataSvcRHTrade2) |
| 원천 | `raw.molit_rh_rent_raw` | 22 | 연립다세대 전월세 원본 (RTMSDataSvcRHRent) |
| 원천 | `raw.molit_offi_trade_raw` | 22 | 오피스텔 매매 원본 (RTMSDataSvcOffiTrade) |
| 원천 | `raw.molit_offi_rent_raw` | 22 | 오피스텔 전월세 원본 (RTMSDataSvcOffiRent) |
| 정제 | `core.legal_dong` | 13 | 법정동 마스터 (전국) |
| 정제 | `core.region` | 4 | 수집 대상 시군구 (서울 25개 구) |
| 정제 | `core.building` | 14 | 건물 마스터 (아파트·빌라·오피스텔 통합). 자연키 (유형, 시군구, 법정동명, 지번, 건물명) |
| 정제 | `core.trade` | 24 | 매매 정제 (유형 통합). (유형, 시군구, 계약월) 단위 delete → insert |
| 정제 | `core.rent` | 23 | 전월세 정제 (유형 통합). (유형, 시군구, 계약월) 단위 delete → insert |

## 1. 개요 (키 컬럼만)

```mermaid
erDiagram
    core_legal_dong ||--o{ core_region : "bjd_cd"
    core_region ||--o{ raw_collect_job : "lawd_cd"
    raw_collect_job ||--o{ raw_molit_apt_trade_raw : "collect_job_id"
    raw_collect_job ||--o{ raw_molit_apt_rent_raw : "collect_job_id"
    raw_collect_job ||--o{ raw_molit_rh_trade_raw : "collect_job_id"
    raw_collect_job ||--o{ raw_molit_rh_rent_raw : "collect_job_id"
    raw_collect_job ||--o{ raw_molit_offi_trade_raw : "collect_job_id"
    raw_collect_job ||--o{ raw_molit_offi_rent_raw : "collect_job_id"
    core_region ||--o{ core_building : "sgg_cd"
    core_legal_dong ||--o{ core_building : "bjd_cd"
    core_legal_dong ||--o{ core_trade : "bjd_cd"
    core_legal_dong ||--o{ core_rent : "bjd_cd"
    core_building ||--o{ core_trade : "building_id"
    core_building ||--o{ core_rent : "building_id"
    raw_molit_apt_trade_raw ||..o| core_trade : "raw_id (APT)"
    raw_molit_rh_trade_raw ||..o| core_trade : "raw_id (VILLA)"
    raw_molit_offi_trade_raw ||..o| core_trade : "raw_id (OFFICETEL)"
    raw_molit_apt_rent_raw ||..o| core_rent : "raw_id (APT)"
    raw_molit_rh_rent_raw ||..o| core_rent : "raw_id (VILLA)"
    raw_molit_offi_rent_raw ||..o| core_rent : "raw_id (OFFICETEL)"

    raw_collect_job["raw.collect_job"] {
        bigint collect_job_id PK
        varchar(20) api_type
        varchar(5) lawd_cd FK
    }
    raw_molit_apt_trade_raw["raw.molit_apt_trade_raw"] {
        bigint raw_id PK
        bigint collect_job_id FK,UK
        integer item_no UK
    }
    raw_molit_apt_rent_raw["raw.molit_apt_rent_raw"] {
        bigint raw_id PK
        bigint collect_job_id FK,UK
        integer item_no UK
    }
    raw_molit_rh_trade_raw["raw.molit_rh_trade_raw"] {
        bigint raw_id PK
        bigint collect_job_id FK,UK
        integer item_no UK
    }
    raw_molit_rh_rent_raw["raw.molit_rh_rent_raw"] {
        bigint raw_id PK
        bigint collect_job_id FK,UK
        integer item_no UK
    }
    raw_molit_offi_trade_raw["raw.molit_offi_trade_raw"] {
        bigint raw_id PK
        bigint collect_job_id FK,UK
        integer item_no UK
    }
    raw_molit_offi_rent_raw["raw.molit_offi_rent_raw"] {
        bigint raw_id PK
        bigint collect_job_id FK,UK
        integer item_no UK
    }
    core_legal_dong["core.legal_dong"] {
        varchar(10) bjd_cd PK
    }
    core_region["core.region"] {
        varchar(5) sgg_cd PK
        varchar(10) bjd_cd FK
    }
    core_building["core.building"] {
        bigint building_id PK
        varchar(10) house_type UK
        varchar(5) sgg_cd FK,UK
        varchar(50) umd_nm UK
        varchar(10) bjd_cd FK
        varchar(50) jibun UK
        varchar(100) building_nm UK
        varchar(20) apt_seq UK
    }
    core_trade["core.trade"] {
        bigint trade_id PK
        bigint building_id FK
        varchar(10) house_type
        varchar(10) bjd_cd FK
    }
    core_rent["core.rent"] {
        bigint rent_id PK
        bigint building_id FK
        varchar(10) house_type
        varchar(10) bjd_cd FK
    }
```

## 2. 전체 (모든 컬럼 + 설명)

아파트 raw 2개, `core.legal_dong`, `core.region` 은 지금과 같아 [README.md](README.md) §2 를 따른다. 아래는 **바뀌거나 새로 생기는 테이블**만 모든 컬럼으로 그린다.

```mermaid
erDiagram
    core_region ||--o{ raw_collect_job : "lawd_cd"
    raw_collect_job ||--o{ raw_molit_rh_trade_raw : "collect_job_id"
    raw_collect_job ||--o{ raw_molit_rh_rent_raw : "collect_job_id"
    raw_collect_job ||--o{ raw_molit_offi_trade_raw : "collect_job_id"
    raw_collect_job ||--o{ raw_molit_offi_rent_raw : "collect_job_id"
    core_region ||--o{ core_building : "sgg_cd"
    core_legal_dong ||--o{ core_building : "bjd_cd"
    core_legal_dong ||--o{ core_trade : "bjd_cd"
    core_legal_dong ||--o{ core_rent : "bjd_cd"
    core_building ||--o{ core_trade : "building_id"
    core_building ||--o{ core_rent : "building_id"
    raw_molit_rh_trade_raw ||..o| core_trade : "raw_id (VILLA)"
    raw_molit_offi_trade_raw ||..o| core_trade : "raw_id (OFFICETEL)"
    raw_molit_rh_rent_raw ||..o| core_rent : "raw_id (VILLA)"
    raw_molit_offi_rent_raw ||..o| core_rent : "raw_id (OFFICETEL)"

    raw_collect_job["raw.collect_job"] {
        bigint collect_job_id PK "수집 job ID"
        varchar(20) api_type "NOT NULL. API 종류 (APT_TRADE, APT_RENT, RH_TRADE, RH_RENT, OFFI_TRADE, OFFI_RENT)"
        varchar(5) lawd_cd FK "NOT NULL. 요청 시군구코드 (API LAWD_CD)"
        varchar(6) deal_ymd "NOT NULL. 요청 계약년월 YYYYMM (API DEAL_YMD)"
        varchar(20) status "NOT NULL. 수집 상태 (RUNNING/SUCCESS/FAILED)"
        integer total_count "API 응답 전체 건수 (totalCount)"
        integer page_count "호출한 페이지 수"
        integer loaded_count "실제 적재 건수 (total_count 와 같아야 SUCCESS)"
        varchar(10) result_code "API 결과 코드 (resultCode)"
        varchar(200) result_msg "API 결과 메시지 (resultMsg)"
        text error_message "실패 시 오류 내용"
        bigint batch_job_execution_id "Spring Batch Job 실행 ID (느슨한 참조)"
        timestamptz started_at "NOT NULL. 수집 시작 시각"
        timestamptz finished_at "수집 종료 시각"
        timestamptz core_applied_at "core 반영 시각 (NULL 이면 미반영)"
    }
    raw_molit_rh_trade_raw["raw.molit_rh_trade_raw"] {
        bigint raw_id PK "원본 행 ID"
        bigint collect_job_id FK,UK "NOT NULL. 수집 job ID"
        integer item_no UK "NOT NULL. 수집 job 내 순번"
        timestamptz collected_at "NOT NULL. 수집 시각"
        varchar sgg_cd "[sggCd] 시군구코드"
        varchar umd_nm "[umdNm] 법정동명"
        varchar mhouse_nm "[mhouseNm] 연립다세대 건물명"
        varchar jibun "[jibun] 지번"
        varchar house_type "[houseType] 주택유형 (다세대/연립/연립다세대)"
        varchar build_year "[buildYear] 건축년도"
        varchar deal_year "[dealYear] 계약년도"
        varchar deal_month "[dealMonth] 계약월"
        varchar deal_day "[dealDay] 계약일"
        varchar deal_amount "[dealAmount] 거래금액 (만원, 천 단위 콤마 포함)"
        varchar exclu_use_ar "[excluUseAr] 전용면적 (㎡)"
        varchar land_ar "[landAr] 대지권면적 (㎡)"
        varchar floor "[floor] 층"
        varchar dealing_gbn "[dealingGbn] 거래유형 (중개거래/직거래)"
        varchar estate_agent_sgg_nm "[estateAgentSggNm] 중개사소재지"
        varchar rgst_date "[rgstDate] 등기일자 (yy.MM.dd)"
        varchar cdeal_type "[cdealType] 해제여부 (O: 해제)"
        varchar cdeal_day "[cdealDay] 해제사유발생일 (yy.MM.dd)"
        varchar sler_gbn "[slerGbn] 매도자 구분"
        varchar buyer_gbn "[buyerGbn] 매수자 구분"
    }
    raw_molit_rh_rent_raw["raw.molit_rh_rent_raw"] {
        bigint raw_id PK "원본 행 ID"
        bigint collect_job_id FK,UK "NOT NULL. 수집 job ID"
        integer item_no UK "NOT NULL. 수집 job 내 순번"
        timestamptz collected_at "NOT NULL. 수집 시각"
        varchar sgg_cd "[sggCd] 시군구코드"
        varchar umd_nm "[umdNm] 법정동명"
        varchar mhouse_nm "[mhouseNm] 연립다세대 건물명"
        varchar jibun "[jibun] 지번"
        varchar house_type "[houseType] 주택유형 (다세대/연립/연립다세대)"
        varchar build_year "[buildYear] 건축년도"
        varchar deal_year "[dealYear] 계약년도"
        varchar deal_month "[dealMonth] 계약월"
        varchar deal_day "[dealDay] 계약일"
        varchar deposit "[deposit] 보증금 (만원, 천 단위 콤마 포함)"
        varchar monthly_rent "[monthlyRent] 월세 (만원, 0 이면 전세)"
        varchar exclu_use_ar "[excluUseAr] 전용면적 (㎡)"
        varchar floor "[floor] 층"
        varchar contract_term "[contractTerm] 계약기간 (yy.MM~yy.MM)"
        varchar contract_type "[contractType] 계약구분 (신규/갱신)"
        varchar use_rr_right "[useRRRight] 갱신요구권 사용 (사용)"
        varchar pre_deposit "[preDeposit] 종전계약 보증금 (만원)"
        varchar pre_monthly_rent "[preMonthlyRent] 종전계약 월세 (만원)"
    }
    raw_molit_offi_trade_raw["raw.molit_offi_trade_raw"] {
        bigint raw_id PK "원본 행 ID"
        bigint collect_job_id FK,UK "NOT NULL. 수집 job ID"
        integer item_no UK "NOT NULL. 수집 job 내 순번"
        timestamptz collected_at "NOT NULL. 수집 시각"
        varchar sgg_cd "[sggCd] 시군구코드"
        varchar sgg_nm "[sggNm] 시군구명"
        varchar umd_nm "[umdNm] 법정동명"
        varchar offi_nm "[offiNm] 오피스텔 단지명"
        varchar jibun "[jibun] 지번"
        varchar build_year "[buildYear] 건축년도"
        varchar deal_year "[dealYear] 계약년도"
        varchar deal_month "[dealMonth] 계약월"
        varchar deal_day "[dealDay] 계약일"
        varchar deal_amount "[dealAmount] 거래금액 (만원, 천 단위 콤마 포함)"
        varchar exclu_use_ar "[excluUseAr] 전용면적 (㎡, 소수 셋째 자리 가능)"
        varchar floor "[floor] 층"
        varchar dealing_gbn "[dealingGbn] 거래유형 (중개거래/직거래)"
        varchar estate_agent_sgg_nm "[estateAgentSggNm] 중개사소재지"
        varchar cdeal_type "[cdealType] 해제여부 (O: 해제)"
        varchar cdeal_day "[cdealDay] 해제사유발생일 (yy.MM.dd)"
        varchar sler_gbn "[slerGbn] 매도자 구분"
        varchar buyer_gbn "[buyerGbn] 매수자 구분"
    }
    raw_molit_offi_rent_raw["raw.molit_offi_rent_raw"] {
        bigint raw_id PK "원본 행 ID"
        bigint collect_job_id FK,UK "NOT NULL. 수집 job ID"
        integer item_no UK "NOT NULL. 수집 job 내 순번"
        timestamptz collected_at "NOT NULL. 수집 시각"
        varchar sgg_cd "[sggCd] 시군구코드"
        varchar sgg_nm "[sggNm] 시군구명"
        varchar umd_nm "[umdNm] 법정동명"
        varchar offi_nm "[offiNm] 오피스텔 단지명"
        varchar jibun "[jibun] 지번"
        varchar build_year "[buildYear] 건축년도"
        varchar deal_year "[dealYear] 계약년도"
        varchar deal_month "[dealMonth] 계약월"
        varchar deal_day "[dealDay] 계약일"
        varchar deposit "[deposit] 보증금 (만원, 천 단위 콤마 포함)"
        varchar monthly_rent "[monthlyRent] 월세 (만원, 0 이면 전세)"
        varchar exclu_use_ar "[excluUseAr] 전용면적 (㎡)"
        varchar floor "[floor] 층"
        varchar contract_term "[contractTerm] 계약기간 (yy.MM~yy.MM)"
        varchar contract_type "[contractType] 계약구분 (신규/갱신)"
        varchar use_rr_right "[useRRRight] 갱신요구권 사용 (사용)"
        varchar pre_deposit "[preDeposit] 종전계약 보증금 (만원)"
        varchar pre_monthly_rent "[preMonthlyRent] 종전계약 월세 (만원)"
    }
    core_legal_dong["core.legal_dong"] {
        varchar(10) bjd_cd PK "법정동코드 10자리 (변경 없음)"
    }
    core_region["core.region"] {
        varchar(5) sgg_cd PK "시군구코드 (변경 없음)"
    }
    core_building["core.building"] {
        bigint building_id PK "건물 ID (API buildingId)"
        varchar(10) house_type UK "NOT NULL. 주거 유형 (APT/VILLA/OFFICETEL)"
        varchar(5) sgg_cd FK,UK "NOT NULL. 시군구코드"
        varchar(50) umd_nm UK "NOT NULL. 법정동명"
        varchar(10) bjd_cd FK "법정동코드 10자리 (시군구+법정동명으로 매칭, 실패 시 NULL)"
        varchar(50) jibun UK "NOT NULL. 지번 (없으면 빈 문자열)"
        varchar(100) building_nm UK "NOT NULL. 건물명 (aptNm/mhouseNm/offiNm)"
        varchar(20) apt_seq UK "단지 일련번호 (APT 전월세에서만 채움)"
        smallint build_year "건축년도 (최초 관측값)"
        varchar(100) road_nm "도로명주소 (APT 전월세에서만 채움)"
        varchar(6) first_seen_ym "NOT NULL. 최초 거래 관측 년월 YYYYMM"
        varchar(6) last_seen_ym "NOT NULL. 최근 거래 관측 년월 YYYYMM"
        timestamptz created_at "NOT NULL. 등록 시각"
        timestamptz updated_at "NOT NULL. 수정 시각"
    }
    core_trade["core.trade"] {
        bigint trade_id PK "매매 거래 ID"
        bigint building_id FK "NOT NULL. 건물 ID"
        varchar(10) house_type "NOT NULL. 주거 유형 (APT/VILLA/OFFICETEL, 건물과 중복)"
        varchar(5) sgg_cd "NOT NULL. 시군구코드"
        varchar(50) umd_nm "NOT NULL. 법정동명"
        varchar(10) bjd_cd FK "법정동코드 10자리 (매칭 실패 시 NULL)"
        varchar(6) deal_ym "NOT NULL. 계약년월 YYYYMM (수집 단위)"
        date deal_date "NOT NULL. 계약일자"
        bigint deal_amount "NOT NULL. 거래금액 (만원)"
        numeric exclu_use_ar "NOT NULL. 전용면적 (㎡)"
        smallint floor "층"
        smallint build_year "건축년도"
        varchar(10) dealing_gbn "거래유형 (중개거래/직거래)"
        varchar(10) sler_gbn "매도자 구분"
        varchar(10) buyer_gbn "매수자 구분"
        varchar(200) estate_agent_sgg_nm "중개사소재지"
        date rgst_date "등기일자 (APT, VILLA)"
        boolean is_canceled "NOT NULL. 해제 여부 (원본 cdealType = O)"
        date cancel_date "해제사유발생일"
        varchar(20) apt_dong "동 (APT 만)"
        boolean is_land_leasehold "토지임대부 여부 (APT 만, 그 외 NULL)"
        bigint collect_job_id "NOT NULL. 출처 수집 job ID"
        bigint raw_id "NOT NULL. 출처 원본 행 ID (테이블은 job 의 api_type 으로 판단, FK 미설정)"
        timestamptz loaded_at "NOT NULL. 적재 시각"
    }
    core_rent["core.rent"] {
        bigint rent_id PK "전월세 거래 ID"
        bigint building_id FK "NOT NULL. 건물 ID"
        varchar(10) house_type "NOT NULL. 주거 유형 (APT/VILLA/OFFICETEL, 건물과 중복)"
        varchar(5) sgg_cd "NOT NULL. 시군구코드"
        varchar(50) umd_nm "NOT NULL. 법정동명"
        varchar(10) bjd_cd FK "법정동코드 10자리 (매칭 실패 시 NULL)"
        varchar(6) deal_ym "NOT NULL. 계약년월 YYYYMM (수집 단위)"
        date deal_date "NOT NULL. 계약일자"
        varchar(10) rent_type "NOT NULL. 임대 유형 (JEONSE: 월세 0, WOLSE)"
        bigint deposit "NOT NULL. 보증금 (만원)"
        bigint monthly_rent "NOT NULL. 월세 (만원, 전세는 0)"
        numeric exclu_use_ar "NOT NULL. 전용면적 (㎡)"
        smallint floor "층"
        smallint build_year "건축년도"
        varchar(10) contract_type "계약구분 (NEW/RENEWAL, 원천 공백이면 NULL)"
        varchar(6) contract_start_ym "계약 시작 년월 YYYYMM"
        varchar(6) contract_end_ym "계약 종료 년월 YYYYMM"
        boolean is_rr_right_used "갱신요구권 사용 여부 (정보 없음=NULL)"
        bigint pre_deposit "종전계약 보증금 (만원)"
        bigint pre_monthly_rent "종전계약 월세 (만원)"
        bigint collect_job_id "NOT NULL. 출처 수집 job ID"
        bigint raw_id "NOT NULL. 출처 원본 행 ID (FK 미설정)"
        timestamptz loaded_at "NOT NULL. 적재 시각"
    }
```

## 3. 제약·인덱스

| 테이블 | 제약 / 인덱스 | 용도 |
|---|---|---|
| `raw.molit_{rh,offi}_{trade,rent}_raw` | `UNIQUE (collect_job_id, item_no)` 하나만 | 페이지 재시도 중복 방지, job 단위 조회 (SDD-001 §5.3) |
| `core.building` | `UNIQUE (house_type, sgg_cd, umd_nm, jibun, building_nm)` | 자연키 (SDD-002 D5) |
| `core.building` | `UNIQUE (apt_seq)` | APT 단지 일련번호 |
| `core.building` | `ix_building_bjd (bjd_cd)` | 동의 건물 목록 (API 4.8) |
| `core.trade`, `core.rent` | `ix_{t}_sgg_date (sgg_cd, deal_date)` | 구 단위 조회, 단위 교체 delete |
| `core.trade`, `core.rent` | `ix_{t}_bjd_date (bjd_cd, deal_date)` | 동 단위 조회 (4.5~4.8, 4.12) |
| `core.trade`, `core.rent` | `ix_{t}_building_date (building_id, deal_date)` | 건물 단위 조회 (4.9~4.11) |
| `core.building`, `core.trade`, `core.rent` | `CHECK (house_type IN ('APT','VILLA','OFFICETEL'))` | SDD-002 D4 |
| `core.rent` | `CHECK (contract_type IN ('NEW','RENEWAL'))`, `CHECK (rent_type IN ('JEONSE','WOLSE'))` | SDD-002 D4 |
