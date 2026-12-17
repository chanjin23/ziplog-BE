# SDD-004. 조회 API — 화면 API 와 `/api/meta`

| 항목 | 내용 |
|---|---|
| 상태 | **설계 확정** (2026-12-14). 구현 완료: PR ①~④ (§9). 남은 것은 백필 후 측정 (§11) |
| 작성일 | 2026-12-14 |
| 범위 | `docs/API.md` §4 화면 API 12개(4.1~4.12)와 §5.1 `/api/meta`. 패키지, 집계 SQL 방식, 기준일·기간, 필터 해석, 코드값, 테스트, 구현 순서 |
| 스택 | Spring Boot 4.2 Web MVC, Spring Data JPA (Hibernate, 네이티브 `@Query`), MapStruct, PostgreSQL 17 (`ziplog-api`) |
| 상위 결정 | TRD A4·A8·A9·A12, SDD-002 D7·D8·D9, `docs/API.md` API1~API16 |
| 선행 | SDD-002 core(`building / trade / rent`), SDD-003 정제(`collect_job.core_applied_at`) |

---

## 1. 목표 / 비목표

### 목표
- `docs/API.md` 의 MVP 화면 API(4.1~4.12)와 설정 조회(5.1)를 core 직접 집계로 구현한다 (API11)
- 구·동·건물이 **같은 집계 코드**로 같은 모양(`DealCards`)을 만든다 (API1)
- 필터 해석·기간·구간 판정·표본 부족 판정을 **서버 한 곳**에서 한다 (API5)

### 비목표
- 응답 캐시·ETag → 백필 후 응답 시간 측정(API-O4)을 보고 도입 (D4)
- 설정 변경(5.2)·배치 실행 API(6.x)·관리자 인증 → 2차 (API15)
- 집계용 mart 테이블 → 측정 후 (SDD-002 D9)
- 데이터 분포에 따른 구간 값 확정(PRD P-O3·P-O4) → 백필 후

---

## 2. 설계 결정

| ID | 결정 | 근거 |
|---|---|---|
| D1 | 패키지는 **화면 리소스별**: `com.ziplog.api.{region, building, budget, meta, stat, common}`. 구·동·건물이 함께 쓰는 집계 SQL 과 `DealCards`·`Stat`·`JeonseRatio` 조립은 `stat` 에 둔다. 2차에 `setting`·`collect` 를 더한다 (API-O7 해소) | API 경로(`/regions`, `/buildings`, `/budget-recommendations`, `/meta`)와 패키지가 1:1 로 맞는다. 데이터 기준(`trade`·`rent`)으로 나누면 화면 하나가 여러 도메인 서비스를 조합해야 한다 |
| D2 | 집계 SQL 은 **JPA 네이티브 `@Query`**(텍스트 블록) + 인터페이스 프로젝션. 선택 필터에 `(:x IS NULL OR …)` 패턴을 쓰지 않는다. 서비스가 필터를 **항상 값이 있는 파라미터**로 정규화해 넘긴다 (§5.3) | 현재 규칙(TRD A8, 컨벤션 §11.1)을 그대로 쓴다. 파라미터가 늘 바인딩되면 SQL 이 정적으로 유지되고 실행 계획이 흔들리지 않는다 |
| D3 | JPA 엔티티는 `Building`·`LegalDong`·`Region`·`Trade`·`Rent` 를 **읽기 전용**으로 둔다. 존재 확인·머리글(이름·지번)은 엔티티 조회, 집계·목록은 네이티브 쿼리 | 리포지토리에 도메인 타입이 필요하고, `ddl-auto: validate` 로 스키마 일치를 확인한다. 쓰기는 batch 만 한다 (TRD A4) |
| D4 | **MVP 는 응답 캐시를 두지 않는다.** ETag 도 두지 않는다. 백필 후 4.2·4.3·4.12 응답 시간을 재서 캐시(기준 시각 + 쿼리 키) 도입을 정한다 | 측정 없이 캐시부터 넣으면 무효화 버그만 늘어난다. 데이터는 하루 한 번 바뀌므로 나중에 붙이기 쉽다 (API.md §2.5 수정) |
| D5 | **데이터 기준일** `dataDate` = `max(raw.collect_job.core_applied_at)` 의 KST 날짜. 집계 마지막 달 `periodEndYm` = 기준일이 속한 달의 **전달** (API-O6 해소) | core 가 실제로 바뀐 시점이라 화면 숫자와 기준일이 어긋나지 않는다. 캐시를 도입하면 같은 값(시각)을 키로 쓴다. 옛 달 백필에도 날짜가 갱신되는 점은 감수한다 |
| D6 | 화면·설정 API 응답 코드값은 **소문자 코드만** (`villa`, `caution`). 한글 라벨은 `/api/meta` 에서만 준다. enum 하나가 DB 코드·API 코드·라벨을 함께 가진다 (§5.6). **컨벤션 §5 를 바꾼다** (API8) | URL 쿼리 값과 응답 값이 같아진다. 라벨이 한 곳에 모인다 |
| D7 | `renew` 미포함(기본)이면 **갱신만 뺀다**: `coalesce(contract_type, 'NEW') IN (:contractTypes)`, `contractTypes = [NEW]`. 포함이면 `[NEW, RENEWAL]`. `contract_type` 이 빈 거래는 신규로 본다 (API-O3 해소, PRD P-O2 는 백필 후 재확인) | 실측(2024-10, 구 1곳) NULL 비율: 아파트 4.4%, 빌라 1.7%, 오피스텔 1.4%. 모르는 건을 버리지 않는다. 계약구분이 없던 옛 기간이 통째로 비지 않는다 |
| D8 | **해제 거래(`is_canceled = true`)는 모든 집계와 내역에서 뺀다** (중위값·거래 수·추이·전세가율·월 부담액·예산 추천·4.11) | 성사되지 않은 가격이다. 실측 해제 비율: 아파트 5.6%, 빌라 4.5%, 오피스텔 4.7% |
| D9 | 월세 보증금 구간은 **항상 하나가 선택된 상태**다. `dep` 가 없으면 **같은 필터로 서울 전체에서 월세 거래가 가장 많은 구간**을 적용하고 응답에 돌려준다. 구·동 목록, 상세 카드의 추이 구간(`wolse.trendDep`), 건물 목록 월세 열(4.8), 월 부담액(4.7·4.10)이 모두 **같은 구간**을 쓴다 (API7 유지, API-O2 해소, API21) | 화면 어디서든 처음 선택된 구간이 같다. "동 최다", "건물 최다" 같은 지역별 기본값은 화면마다 눌린 버튼이 달라져 쓰지 않는다 |
| D10 | 전세가율의 크기 구간: 요청 `size` 가 `all` 이면 **그 유형·그 계산 단위에서 전세 거래가 가장 많은 크기 구간**으로 계산하고 응답 `size` 로 돌려준다 (API-O8 해소, 데모 규칙) | 전세가율은 같은 크기끼리 나눠야 의미가 있다 (PRD F4-1) |
| D11 | 크기·보증금 구간은 **조회할 때 설정값 경계로 판정**한다. core 에 구간 컬럼을 두지 않는다 (SDD-002 D7 유지, API-O12 해소) | 경계를 바꿔도 재계산이 없다. 성능 문제는 백필 후 측정으로 확인한다 |
| D12 | 테스트는 **테스트 전용 DB `ziplog_api_test`** 를 자동 생성해 migrate 하고, 테스트마다 작은 SQL 픽스처로 중위값·필터를 검증한다. 컨트롤러는 MockMvc 로 파라미터 검증·오류 코드만 본다 (§8) | 중위값·구간 판정이 SQL 에 있어 SQL 까지 검증해야 한다. 지금 api 테스트 설정은 로컬 `ziplog` DB 에 migrate 해 적재 데이터와 섞인다 |
| D13 | 구현은 **PR 4개**로 나눈다 (§9) | 공통 기반 → 집계 핵심 → 건물 → 부가 기능 순서로 리뷰 가능한 크기를 유지한다 |

---

## 3. 패키지·클래스 구성 (`com.ziplog.api`)

> 그림으로 보기: [`docs/diagrams/api-request-flow.html`](../diagrams/api-request-flow.html) (계층 · 화면별 API · 동 상세 시퀀스), GitHub 에서는 [`docs/diagrams/README.md`](../diagrams/README.md)

```
com.ziplog.api
├── region          # 4.1~4.7  /api/regions/**
│   ├── controller   RegionController
│   ├── dto          DongSearchResponseDto, SeoulSummaryResponseDto, GuListResponseDto, GuDetailResponseDto,
│   │                DongListResponseDto, DongDetailResponseDto
│   ├── entity       LegalDong, Region
│   ├── repository   LegalDongRepository, RegionRepository (+ 동 검색·목록 네이티브 쿼리)
│   └── service      RegionService, RegionValidate
├── building        # 4.8~4.11  /api/buildings/**
│   ├── controller   BuildingController
│   ├── dto          BuildingListResponseDto(목록 한 줄), BuildingDetailResponseDto, BuildingTradeResponseDto(거래 한 건)
│   ├── entity       Building
│   ├── repository   BuildingRepository (+ 거래 면적 네이티브 쿼리), BuildingTradeRepository (4.11 매매 ∪ 전월세)
│   └── service      BuildingService, BuildingValidate
├── budget          # 4.12  /api/budget-recommendations
│   ├── controller   BudgetController
│   ├── dto          BudgetSearchRequestDto(예산·정렬·limit), BudgetRecommendationResponseDto
│   ├── repository   BudgetRepository (GROUPING SETS 로 구·동·동×유형 한 번에)
│   └── service      BudgetService
├── meta            # 5.1  /api/meta
│   ├── controller · dto · service     (기준일은 stat 의 PeriodService)
├── stat            # 공용 집계: 필터 해석, 기간, Stat·DealCards·JeonseRatio·월 부담액
│   ├── dto          StatFilter(정규화된 필터), StatQuery(SQL 파라미터 묶음), DataBaseline(기준일·끝 달), Period, Stat, TrendPoint, DealCards, DealStats(4.8 한 줄),
│   │                JeonseRatio, RatioTarget(건물 전세가율 대상),
│   │                MonthlyCostResponseDto(4.7·4.10 공용)
│   ├── entity       Trade, Rent
│   ├── repository   TradeStatRepository, RentStatRepository (네이티브 집계), JeonseRatioRepository (유형 × 크기 칸),
│   │                ActivityRepository (머리글 건수),
│   │                DataDateRepository (기준일)
│   └── service      FilterResolver, PeriodService, DealCardsService, JeonseRatioService, MonthlyCostService
└── common
    ├── aop          로깅 AOP (controller·service, 컨벤션 §13)
    ├── code         HouseType, DealType, SizeBand, DepositBand, ContractType, JeonseRatioLevel, RentType, DongSort, BuildingSort, BudgetSort, TradeTab, RatioBasis (§5.6)
    ├── config       SettingProperties (@ConfigurationProperties "ziplog.settings"), SettingConfig (KST Clock)
    ├── dto          PageResponse, FilterRequestDto(공통 필터 쿼리), CodeLabelDto, PageRequestDto(페이징 쿼리)
    └── exception    GlobalException, ErrorCode, ErrorResponse, GlobalExceptionHandler
```

- 클래스 이름은 구현하며 바뀔 수 있다. 정해 두는 것은 **패키지 경계**: 화면 리소스 패키지는 `stat` 을 호출하고, `stat` 은 리소스 패키지를 모른다
- `mapper` 는 MapStruct (엔티티 → DTO). 집계 결과는 프로젝션을 서비스가 DTO 로 조립한다. 건물 응답(4.8·4.9)도 머리글보다 집계 필드가 많아 서비스가 빌더로 조립하고 `BuildingMapper` 는 두지 않았다

---

## 4. 엔드포인트 → 집계

| API | 집계 범위 (인덱스) | 내용 |
|---|---|---|
| 4.1 동 검색 | `legal_dong` (UMD, 활성, 서울 `region`) + 동별 24개월 거래 수 (`bjd_cd, deal_date`) | 이름 부분 일치, 거래 수 순. 필터 무관 |
| 4.2 서울 요약 | trade·rent 기간 전체 (`deal_date` 범위, 인덱스 없음 → API-O4) | `Stat` 매매·전세 + 월세 구간 3개, 총 거래 수 |
| 4.3 구 목록 | `GROUP BY sgg_cd` (`sgg_cd, deal_date`) | `deal` 하나의 `Stat`. 거래 없는 구도 25개 전부 |
| 4.4 구 상세 | `sgg_cd = ?` | `DealCards` + 머리글 |
| 4.5 동 목록 | `GROUP BY bjd_cd` (`bjd_cd, deal_date`) | `sggCd` 지정이면 활성 동 전부, 없으면 **기간 안 거래가 있는 동**만 정렬·`limit` (high·low 는 중위값, count 는 거래 수, 같으면 `bjdCd` 순) |
| 4.6 동 상세 | `bjd_cd = ?` | `DealCards` + 유형별 `JeonseRatio`(basis `dong`, PR ③). `buildingCount`·`tradeCount24m` 은 필터 무관 24개월 |
| 4.7 동 월 부담액 | `bjd_cd = ?` | 거래별 월 부담액의 중위값 (§5.5) |
| 4.8 건물 목록 | `bjd_cd = ?` → `GROUP BY building_id` | 건물별 `Stat` 3개 + `JeonseRatio`. 기간 안 거래 0건 건물 제외, 페이징 |
| 4.9 건물 상세 | `building_id = ?` (`building_id, deal_date`) | `DealCards` + `JeonseRatio`(건물 우선, 부족하면 동) |
| 4.10 건물 월 부담액 | `building_id = ?` | 4.7 과 같은 계산 |
| 4.11 거래 내역 | `building_id = ?`, 최근 24개월 | trade ∪ rent 최신순 페이징 |
| 4.12 예산 추천 | 서울 전체 `GROUP BY bjd_cd` | 예산 안 거래 수 순위 + 구별 건수 |
| 5.1 meta | `raw.collect_job` 기준일 + 설정값 | §5.1 |

- `bjd_cd` 가 NULL 인 거래(법정동 매칭 실패)는 구·서울 집계에는 들어가고 동·건물 단위 집계에서는 빠진다
- "서울 25개 구" 와 "서울 활성 법정동" 은 `core.region` 에 있는 구와 그 구의 `legal_dong`(`level = 'UMD'`, `is_active`)이다

---

## 5. 공통 규칙 구현

### 5.1 기준일과 기간 (D5)

```sql
SELECT max(core_applied_at) FROM raw.collect_job
```

| 값 | 계산 |
|---|---|
| `dataDate` | 위 값의 KST 날짜 (`yyyy-MM-dd`). 반영된 데이터가 없으면 `null` |
| `periodEndYm` | `dataDate` 의 달 − 1개월. `dataDate` 가 `null` 이면 오늘(KST) 기준 전달 |
| `Period` | `to = periodEndYm`, `from = to − (period − 1)` (6 또는 12개월) |
| 추이 | `periodEndYm` 까지 24개월, 오래된 달부터. 거래 없는 달은 `count 0, median null` 로 채운다. 마지막 달 `reporting = true` |
| 4.1·4.4·4.6·4.9 의 `tradeCount24m`, 4.11 | 추이와 같은 24개월 |

- 범위 조건은 `deal_ym`(문자열) 대신 **`deal_date` 범위**(`>= from 1일 AND < to 다음 달 1일`)로 건다. 인덱스가 `(…, deal_date)` 다 (SDD-002 D8)
- 기준일 조회는 요청마다 한 번 한다 (캐시 없음, D4)

### 5.2 공통 필터 해석 (`FilterResolver`)

요청 쿼리(`house, size, period, renew, deal, dep`, API.md §2.1)를 **항상 값이 채워진** `StatFilter` 로 바꾼다.

| 요청 | 정규화 값 | 잘못된 값 |
|---|---|---|
| `house` | `houseTypes` (DB 코드 목록). 없거나 모르는 값만 있으면 3종 전부. 모르는 값은 무시 | — |
| `size` | `minArea`(초과) / `maxArea`(이하). `all` 이면 `-1` / `99999` | `400 COMMON-001` |
| `period` | `6` / `12` → `from`, `to` (§5.1) | `400 COMMON-001` |
| `renew` | `contractTypes`: 없으면 `[NEW]`, `1` 이면 `[NEW, RENEWAL]` (D7) | `1` 외 값은 미포함으로 본다 |
| `deal` | `sale` / `jeonse` / `wolse`. 기본 `jeonse` | `400 COMMON-001` |
| `dep` | `minDeposit`(초과) / `maxDeposit`(이하). 없으면 **서울 최다 구간** (§5.4) | `400 COMMON-001` |

- 경계값은 설정(`SettingProperties`)에서 읽는다. 하한 `null` 은 `-1`, 상한 `null` 은 면적 `99999`·보증금 `Long.MAX_VALUE` 로 바꿔 넘긴다. SQL 은 늘 `exclu_use_ar > :minArea AND exclu_use_ar <= :maxArea` 꼴이다

### 5.3 집계 SQL 형태 (D2)

중위값은 `percentile_cont(0.5)` 를 **`numeric` 으로 바꾼 뒤** 반올림한다 (API.md §2.3). `double precision` 의 `round` 는 0.5 를 짝수 쪽으로 보내(92.5 → 92) 반올림과 다르다.

```java
// 전세 기간 통계 (동)
@Query(value = """
        SELECT round(percentile_cont(0.5) WITHIN GROUP (ORDER BY r.deposit)::numeric)::bigint AS median
             , count(*) AS count
          FROM core.rent r
         WHERE r.bjd_cd = :bjdCd
           AND r.deal_date >= :fromDate
           AND r.deal_date < :toDateExclusive
           AND r.rent_type = 'JEONSE'
           AND r.house_type IN (:houseTypes)
           AND r.exclu_use_ar > :minArea
           AND r.exclu_use_ar <= :maxArea
           AND coalesce(r.contract_type, 'NEW') IN (:contractTypes)
        """, nativeQuery = true)
StatRow findJeonseStatByDong(...);
```

- SQL 은 컨벤션 §15 의 정렬 규칙을 따른다
- 구현: 필터 파라미터는 `StatQuery` 하나로 묶어 `@Param("q")` 로 넘기고 SQL 에서 `:#{#q.minArea}` 로 읽는다. SELECT·WHERE 조각은 리포지토리의 문자열 상수로 두고 단위별 조건만 이어 붙인다 (`STAT + FILTER + "AND r.bjd_cd = :bjdCd"`)
- 전월세는 한 쿼리가 `kind`(jeonse / d1 / d2 / d3)로 묶어 전세 보증금과 구간별 월세 중위값을 함께 낸다. 추이도 `(kind, deal_ym)` 로 묶는다
- 단위(서울·구·동·건물)마다 WHERE 의 지역 조건만 다르다. 같은 모양의 쿼리를 단위별 메서드로 두고, 집계 로직(구간 판정·Stat 조립)은 `stat.service` 한 곳에 둔다
- 월세 보증금 구간별 집계는 `CASE WHEN deposit <= :dep1Max THEN 'd1' WHEN deposit <= :dep2Max THEN 'd2' ELSE 'd3' END` 로 묶는다. 구간 **코드·개수는 고정**이고 경계만 설정값이다 (API.md 5.2: 코드 변경 불가). 크기 구간도 같은 방식
- `sampleShortage = count < minSample` 은 서비스가 판정한다

### 5.4 월세 기본 구간 (D9)

```
dep 요청 있음 → 그 구간
dep 요청 없음 → 같은 필터(house, size, period, renew)로 서울 전체 월세 거래를 보증금 구간별로 세어 가장 많은 구간
               (동률이면 구간 순서가 앞선 것)
```

- 4.2 의 `wolse.bands[].count` 와 같은 집계라, 4.2 를 부르는 화면에서는 FE 가 이미 아는 값이다. 다른 API 는 서버가 한 번 더 센다
- 적용한 구간은 응답의 `dep`(4.3·4.5), `wolse.trendDep`(4.4·4.6·4.9), `content[].wolse.dep`(4.8), `wolse.dep`(4.7·4.10) 로 돌려준다

### 5.5 전세가율과 월 부담액

- 전세가율(3.5) = 전세 보증금 중위값 ÷ 매매 중위값, 같은 유형·크기 구간. `size=all` 이면 그 계산 단위에서 전세 거래가 가장 많은 크기 구간 (D10)
- 건물(4.8·4.9): 건물 × 크기의 매매·전세가 둘 다 `minSampleBuilding` 이상이면 `basis = building`, 아니면 동 × 유형 × 크기로 다시 계산하고 `basis = dong`
- 구현: `JeonseRatioRepository` 가 크기 필터 없이 (단위, 유형, 크기 구간, 매매/전세) 칸마다 중위값·건수를 한 번에 낸다. 크기 구간은 `CASE` 로 판정하고 경계는 설정값 (`StatQuery.size1Max~size3Max`). 기간·유형·갱신 필터와 해제 제외는 카드와 같다
- 크기 고르기(`size=all`): 전세 건수 최다, 같으면 매매 건수 최다, 그다음 앞 구간. 거래가 전혀 없으면 `r1`
- 건물의 크기는 **건물 거래로** 고르고, 동으로 대체할 때도 그 크기를 쓴다. 건물에 매매·전세가 하나도 없으면(월세만) 동 × 유형에서 고른다
- `bjd_cd` 가 NULL 인 건물은 대체할 동이 없어 표본이 모자라도 `basis = building`
- 건물 유형이 `house` 필터에 없으면 카드처럼 거래 0건으로 보고 `ratio = null`, `basis = building`
- 등급은 표시하는 값(소수 둘째 자리 반올림)으로 판정한다 (0.695 → 0.70 → `caution`)
- 등급: `ratio < caution` → `normal`, `< high` → `caution`, 그 이상 `high`
- 4.8 건물 목록: 동 안 건물별 매매·전세·월세(적용한 `dep` 구간) 중위값을 한 번에 집계하고, 세 칸 거래 수 합이 0 인 건물은 뺀다 (그래서 `dep` 를 바꾸면 월세만 있던 건물이 빠질 수 있다). 정렬·페이징은 서비스가 하고, 전세가율은 그 페이지 건물만 계산한다
- 4.9 `areas`: 최근 24개월 거래(해제 제외, 필터 무관)의 전용면적 중복 제거
- 월 부담액 구현: 전월세 집계와 같은 `kind`(jeonse / d1 / d2 / d3) 묶음에서 중위값 대상만 `monthly_rent + deposit × rate / 1200` 으로 바꾼 쿼리 하나. 금리는 `0 ≤ rate ≤ 20`, 밖이면 `400 COMMON-001`. 응답 `rate` 는 적용한 금리
- 4.12 예산 추천: 매매(`deal_amount ≤ maxPrice`) 또는 전월세(`rent_type`, `deposit ≤ maxDeposit`, `monthly_rent ≤ maxRent`, 전세는 `maxRent` 제한 없음)를 `GROUPING SETS ((sgg_cd), (bjd_cd), (bjd_cd, house_type))` 로 한 번에 집계한다. 공통 필터(유형·크기·기간·갱신)와 해제 제외는 같고 `dep` 는 쓰지 않는다
  - 동 순위는 법정동 매칭된 거래만, 구 건수(`gus`)는 매칭 실패 거래도 센다 (§4 규칙과 같다)
  - `mainHouseType`: 예산 안 거래가 가장 많은 유형, 같으면 아파트 → 빌라 → 오피스텔. `jeonseRatio` 는 그 유형의 동 기준 전세가율(결과 동들을 한 쿼리로)
  - 정렬 `count` 는 건수 많은 순, `low` 는 중위값 낮은 순(같으면 건수 많은 순), 마지막은 `bjdCd` 순. `deal` 누락은 `400 COMMON-001`, 필수 상한 누락은 `400 BUDGET-001`, 음수 상한·`limit` 1~100 밖은 `400 COMMON-001`
- 4.11 거래 내역: 같은 계약일은 적재 id 큰 순. 탭(`type`)은 거래 유형 목록 파라미터로 바꿔 SQL 모양을 고정한다. `period` 는 무시하고 `house, size, renew` 만 적용
- 월 부담액(4.7·4.10) = `monthly_rent + deposit × rate ÷ 100 ÷ 12` 를 **거래마다** 계산한 뒤 중위값 (전세는 `monthly_rent = 0`). 월세는 §5.4 구간 안의 거래만

### 5.6 코드값 enum (D6)

| enum | DB 코드 | API 코드 | 라벨 |
|---|---|---|---|
| `HouseType` | `APT` / `VILLA` / `OFFICETEL` | `apt` / `villa` / `officetel` | 아파트 / 빌라 / 오피스텔 |
| `DealType` | — | `sale` / `jeonse` / `wolse` | 매매 / 전세 / 월세 |
| `SizeBand` | — | `r1` / `r15` / `r2` / `r3` | 설정값 |
| `DepositBand` | — | `d1` / `d2` / `d3` | 설정값 |
| `ContractType` | `NEW` / `RENEWAL` | `new` / `renewal` | 신규 / 갱신 |
| `JeonseRatioLevel` | — | `normal` / `caution` / `high` | 일반 / 주의 / 높음 |

- API 코드에 `@JsonValue`, 요청 파싱은 `fromCode(String)`(모르는 값이면 `GlobalException(INVALID_PARAMETER)`)
- 구간 라벨·경계는 설정값이라 enum 에 두지 않는다

---

## 6. 설정 (`application.yaml`, `ziplog.settings.*`)

MVP 설정은 파일에 두고 바꾸면 재배포한다 (API.md §5). `SettingProperties`(`@ConfigurationProperties`)로 읽고 기동 시 검증한다 (구간 경계 오름차순·끊김 없음, `caution < high`).

```yaml
ziplog:
  settings:
    size-bands:
      - { code: r1,  label: 원룸,        min-area: null, max-area: 26 }
      - { code: r15, label: 1.5룸,       min-area: 26,   max-area: 36 }
      - { code: r2,  label: 투룸,        min-area: 36,   max-area: 50 }
      - { code: r3,  label: 쓰리룸 이상, min-area: 50,   max-area: null }
    deposit-bands:
      - { code: d1, label: 1천만 이하, min: null, max: 1000 }
      - { code: d2, label: 1천~5천만,  min: 1000, max: 5000 }
      - { code: d3, label: 5천만 초과, min: 5000, max: null }
    jeonse-ratio: { caution: 0.7, high: 0.8 }
    default-rate: 4.0
    min-sample: 5
    min-sample-building: 3
    budget-defaults: { max-price: 60000, jeonse-max-deposit: 25000, wolse-max-deposit: 3000, max-rent: 60 }
```

값은 임시다 (PRD P-O3·P-O4·P-O7). 백필 후 분포를 보고 정한다.

---

## 7. 오류

`docs/API.md` §7 의 코드를 그대로 쓴다. 새 코드는 없다.

| 상황 | 코드 |
|---|---|
| 필터·페이징·`limit`·`rate` 범위 밖, 필수 파라미터 누락 | `400 COMMON-001` |
| `core.region` 에 없는 `sggCd` | `404 REGION-001` |
| 서울 활성 법정동이 아닌 `bjdCd` | `404 REGION-002` |
| 없는 `buildingId` | `404 BUILDING-001` |
| 4.12 거래 유형별 필수 상한 누락 | `400 BUDGET-001` |

---

## 8. 테스트 (D12)

| 대상 | 방식 |
|---|---|
| 집계 SQL·서비스 | `IntegrationTestSupport`(api 용) 상속. 테스트 DB **`ziplog_api_test`** 를 없으면 만들고(`TEST_DB_URL` 로 대체 가능) Flyway 로 V1~ 을 적용. 테스트마다 `@Sql` 픽스처로 `region`·`building`·`trade`·`rent` 몇 건을 넣고 **손으로 계산한 중위값**과 비교 |
| 필터·기간 | 경계값(면적 26.00 / 26.01, 보증금 1000 / 1001), `renew`, 해제 거래 제외, `contract_type` NULL, 기간 밖 거래 |
| 컨트롤러 | `@WebMvcTest` + MockMvc. 파라미터 검증, 오류 코드·응답 형식, 소문자 코드 직렬화 |
| `FilterResolver`·`PeriodService` | 단위 테스트 (Mockito) |

- api 테스트는 `test` 프로필(`src/test/resources/application-test.yaml`)로 DB URL 을 `ziplog_api_test` 로 바꾸고 migrate 를 켠다. batch 테스트 DB(`ziplog_batch_test`)와도 분리한다. 픽스처는 `src/test/resources/sql/`, 정리는 `cleanup.sql`
- 픽스처의 `raw.collect_job.core_applied_at` 으로 기준일을 고정해 기간 계산을 결정적으로 만든다

---

## 9. 구현 순서 (D13)

| PR | 범위 | 완료 조건 |
|---|---|---|
| ① 기반 | `common`(예외·핸들러·코드 enum·로깅 AOP·`PageResponse`·필터 DTO), `SettingProperties`, 엔티티 5개, 테스트 DB 지원, `stat` 의 `FilterResolver`·`PeriodService` + **5.1 `/api/meta`**, **4.1 동 검색** | `./gradlew build` 통과, 로컬 DB 로 두 API 응답 확인 |
| ② 지역 집계 | `stat` 의 `Stat`·`TrendPoint`·`DealCards`·월세 기본 구간 + **4.2~4.6** | 픽스처 중위값 일치, 로컬 데이터 응답 확인 |
| ③ 건물 | `JeonseRatio`(건물·동 기준) + **4.8, 4.9, 4.11** (4.6 의 전세가율 포함) | 건물 우선/동 대체 분기 테스트 |
| ④ 부가 | 월 부담액 **4.7, 4.10**, 예산 추천 **4.12** | 거래별 계산 중위값 테스트, `BUDGET-001` |

- 각 PR 은 `feat/…` 브랜치, PR 본문 템플릿을 따른다
- 응답 시간 측정(API-O4)과 캐시 결정은 백필 후 별도 작업

---

## 10. 다른 문서 반영

| 문서 | 변경 | 시점 |
|---|---|---|
| `docs/API.md` | §2.1 `dep` 설명, §2.5 캐시(MVP 제외), §3.4 `trendDep`, 4.7·4.8·4.10 기본 구간, 4.11 해제 거래 문구, §8 집계 방식, §9 API17~API23 추가, §10 열린 이슈(O2·O3·O6·O7·O8·O12) 해소 표시 | 이 문서와 함께 |
| `docs/TRD.md` | A8(api 집계는 네이티브 쿼리), A12(api 패키지) | 이 문서와 함께 |
| `docs/conventions/coding-style.md` | §1 api 패키지 트리, §5 응답 코드값(소문자 코드 + 라벨은 `/api/meta`) | 이 문서와 함께 |
| `CLAUDE.md` | 패키지 규칙, 현재 단계 | 이 문서와 함께 |
| `docs/PRD.md` | F4-7 `size=all` 전세가율 규칙, P-O2 잠정 결정, F1-4 기본 구간이 서울 기준임을 명시 | 이 문서와 함께 |
| `docs/sdd/README.md` | SDD-004 행·해야 할 일 | 이 문서와 함께 |

---

## 11. 열린 이슈

| ID | 이슈 | 현재 안 | 확인 방법 |
|---|---|---|---|
| O1 | core 직접 집계 성능 (API-O4). 4.2·4.12 는 서울 전체 기간 스캔이고 `deal_date` 단독 인덱스가 없다 | 캐시 없이 시작 (D4) | 36개월 백필 후 p95 측정. 느리면 캐시 → 인덱스 → mart 순으로 검토 |
| O2 | `contract_type` NULL 비율 (PRD P-O2) | NULL = 신규 (D7) | 백필 후 연도별 NULL 비율 |
| O3 | 크기·보증금 구간 값, 건물 전세가율 최소 표본 (PRD P-O3·P-O4) | §6 임시 값 | 백필 후 분포 분석 |
| O4 | 서울 최다 월세 구간(§5.4)을 API 마다 다시 세는 비용 | 요청마다 계산 | O1 측정에 포함. 캐시를 도입하면 함께 캐시 |
