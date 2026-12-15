# SDD-003. 수집 파이프라인 — 1단계 수집 (API → raw) · 2단계 정제 (raw → core)

| 항목 | 내용 |
|---|---|
| 상태 | **1단계(수집) 구현 완료** (V21, 2026-12-11). SQL 을 MyBatis 로 전환 (D16, 2026-12-14). 36개월 백필은 실행 전 확인 대기. **2단계(정제) 구현 완료** (§10, D17~D25, V22, 2026-12-14) |
| 작성일 | 2026-12-11 |
| 범위 | 국토교통부 실거래 API 6종 → `raw` 적재. 재수집 요청 테이블, 폴링, 정기 수집, 수동 요청, 실패·한도 처리, 초기 백필. 2단계: `raw` → `core` 정제 (§10) |
| 스택 | Spring Batch 6 (`ziplog-batch`), `RestClient`, MyBatis 3.5 (`mybatis-spring-boot-starter` 4.1, XML 매퍼), PostgreSQL 17, Flyway |
| 상위 결정 | TRD A4~A6·A10·A11, SDD-001 D4·§5.2·§7, SDD-002 D1·D2·§6, `docs/API.md` §6 |
| 선행 | SDD-002 마이그레이션 V14~V20 (빌라·오피스텔 raw, `api_type` 6종) |

---

## 1. 목표 / 비목표

### 목표
- API 6종(SDD-002 §2.1)을 수집 단위 `(api_type, 구, 월)` 마다 **페이지 전부** 받아 raw 에 스냅샷으로 쌓는다 (SDD-001 D4)
- 수동·정기 수집을 **요청 테이블 하나**로 실행한다 (TRD A5·A10)
- 페이지 실패·일일 호출 한도·재기동에도 단위 상태가 `collect_job` 에 정확히 남는다
- 화면에 필요한 **최근 36개월**을 처음에 백필한다

### 비목표
- raw 보존 정책(30일 삭제) 실행, 화면 기준일 → 후속 (§10.7). raw → core 정제는 2단계로 §10 에서 정한다
- 관리자 API(`/api/admin/collect-requests`, `/collect-jobs`) 구현 → 인증과 함께 2차 (API15). 테이블은 이 문서가 정한다
- 전체 이력 백필 (아파트 매매 2006~, 전월세 2011~) → 후속 (O4)

---

## 2. 실행 구조

> 그림으로 보기: [`docs/diagrams/batch-pipeline.html`](../diagrams/batch-pipeline.html) (전체 흐름 · 단위 처리 순서 · 상태 변화), GitHub 에서는 [`docs/diagrams/README.md`](../diagrams/README.md)

```mermaid
sequenceDiagram
    participant OP as 운영자 (실행 인자)
    participant SCH as 정기 수집 @Scheduled(cron)
    participant DB as PostgreSQL
    participant POL as 폴링 @Scheduled(1분)
    participant JOB as collectJob (Tasklet)
    participant API as 국토교통부 API

    alt 수동
        OP->>DB: 검증 후 INSERT collect_request (MANUAL, PENDING)
    else 정기
        SCH->>DB: 겹침 없으면 INSERT collect_request (SCHEDULED, PENDING)
    end
    loop 1분마다
        POL->>DB: SELECT … PENDING ORDER BY requested_at LIMIT 1 FOR UPDATE SKIP LOCKED
        POL->>DB: UPDATE status = RUNNING
        POL->>JOB: JobOperator.start(collectJob, requestId)
        loop 단위 (종류 → 구 → 월)
            JOB->>DB: INSERT collect_job (RUNNING)
            loop 페이지 1..N
                JOB->>API: GET (재시도 최대 3회)
                JOB->>DB: raw 다중 VALUES INSERT (페이지 1,000행)
            end
            JOB->>DB: UPDATE collect_job SUCCESS / FAILED
        end
        POL->>DB: UPDATE collect_request DONE / FAILED
    end
```

- `ziplog-batch` 는 **상주 프로세스**가 된다. actuator(health) 만 연다 (TRD A11)
- 요청은 **한 번에 1건**, 먼저 들어온 순서(FIFO)로 처리한다. batch 는 1대다 (TRD A10)

---

## 3. 설계 결정

| ID | 결정 | 근거 |
|---|---|---|
| D1 | SDD-003 은 단계로 나눈다. 이번에는 **1단계 수집(API → raw)** 만 확정하고, 2단계 정제(raw → core)는 §10 에 자리만 둔다 | 수집부터 구현한다. 수집만 돌면 `collect_job.core_applied_at` 은 NULL 로 쌓이고, 2단계가 이를 처리한다 |
| D2 | 요청 테이블은 **`raw.collect_request`**. `data_types`·`sgg_cds` 는 `VARCHAR[]` 이고, "구 전체" 요청은 등록할 때 **실제 구 목록으로 펼쳐** 저장한다. `unit_count` 를 저장하고, `raw.collect_job.collect_request_id` 로 단위 결과와 잇는다 | `collect_job` 옆에 둔다. 단위를 행으로 펼치면 백필 요청 하나에 수천 행이 생긴다. 등록 시점에 범위를 고정해야 나중에 `region` 이 바뀌어도 요청 내용이 같다 |
| D3 | **요청 1건 = JobExecution 1개.** `collectJob`(JobParameters `requestId`) 의 Step 하나에서 **Tasklet** 이 단위를 순서대로 처리한다 | 실패·재시작 경계가 단위(한 번에 다 받아야 유효한 스냅샷)라 chunk 의 chunk 단위 커밋·재시작·항목 skip 을 쓸 곳이 없다. 페이지가 이미 1,000행이라 페이지마다 INSERT 한 번이 곧 chunk 다. 단위별 JobExecution 은 백필에서 메타 테이블만 키운다 |
| D4 | Tasklet 은 `execute()` 한 번에 **단위 하나**를 처리하고 `CONTINUABLE` 을 돌려준다. `collect_job` 상태 변경과 페이지 적재는 각각 **별도 트랜잭션**으로 바로 커밋한다 | 단위 전체를 Step 트랜잭션 하나로 묶으면 실패 시 FAILED 기록까지 롤백되고 RUNNING 이 밖에서 안 보인다 |
| D5 | 정기 수집: **매일 04:00 KST 최근 3개월**(이번 달 포함), **매월 1일에는 최근 12개월**(3개월 요청을 대신함). 6종 전부, `collect_enabled` 구 전부. cron·개월 수는 설정값. **정기 요청에는 단위 한도(§5.1)를 적용하지 않는다** (구현 시 확정: 매월 1일 요청은 6종 × 25개 구 × 12개월 = 1,800단위로 한도 1,000 을 넘는다. API 당 300단위라 일일 한도에는 여유) | 신고 지연(30일)과 사후 해제를 반영한다 (SDD-001 §6). 하루 450단위, API 당 약 100~150회 호출로 한도(10,000)에 여유가 있다 |
| D6 | 정기 요청이 PENDING/RUNNING 요청과 **같은 단위를 하나라도** 포함하면 그날 정기 요청은 **건너뛰고 warn 로그**만 남긴다 | 같은 단위를 두 번 호출하지 않는다. 다음 날 정기 수집이 다시 덮는다. 겹치는 단위만 빼면 요청이 직사각형 범위(D2)로 표현되지 않는다 |
| D7 | 수동 요청(백필·재수집)은 **batch 실행 인자로 등록**한다: `--collect.request=…`. 관리자 API(6.1)와 같은 검증을 거쳐 MANUAL 요청을 INSERT 하고 **바로 종료**한다. 이 모드에서는 스케줄러·웹을 켜지 않는다 | 관리자 API 는 2차다. psql 직접 INSERT 는 단위 한도·겹침 검사를 사람이 챙겨야 한다. 실행 경로는 정기 수집과 같은 요청 테이블 하나다 (TRD A10) |
| D8 | 페이지 호출은 타임아웃·연결 오류·5xx 에 **1s / 2s / 4s 백오프로 최대 3회 재시도**한다. 그래도 실패하거나 `resultCode ≠ 000` 이면 **그 단위만 FAILED** 로 두고 다음 단위로 간다. 요청은 단위가 하나라도 FAILED 면 FAILED | 일시 오류는 재시도로 넘긴다. 한 단위 실패가 나머지 수집을 막지 않는다. 실패한 단위는 6.4 로 찾아 다시 요청한다 |
| D9 | **일일 호출 한도 초과**(코드 `22`)를 받으면 현재 단위를 FAILED 로 두고 **요청 전체를 즉시 중단**(FAILED)한다. 남은 단위는 실행하지 않는다. 호출 수를 미리 세는 카운터는 두지 않는다 | 한도를 넘긴 뒤의 호출은 전부 실패한다. 백필은 요청당 단위 한도(1,000)로 나눠 넣어 한도에 걸리지 않게 한다 |
| D10 | batch 가 기동할 때 **RUNNING 으로 남은 요청과 `collect_job` 을 FAILED 로 정리**한다 (`error_message = 'batch 재기동으로 중단'`). Spring Batch 메타의 STARTED 실행도 FAILED 로 표시한다 | 자동으로 다시 시작하면 모르는 사이에 한도를 쓴다. batch 가 1대라 다른 인스턴스의 실행을 끊을 위험이 없다 |
| D11 | 응답은 **JDK StAX 범용 파서**로 `<item>` 을 `Map<필드, 원문>` 으로 읽고, **`MolitApiType` enum** 이 가진 "API 필드 → raw 컬럼" 목록으로 INSERT 를 만든다. 목록에 없는 새 필드는 warn 로그만 남긴다 | raw 는 전부 VARCHAR 원문이라 응답 DTO 6개가 주는 이점이 없다. 새 필드는 새 마이그레이션으로 컬럼을 추가한다 (SDD-001 §5.3) |
| D12 | 초기 백필은 **최근 36개월 × 6종 × 25개 구 = 5,400단위**. 종류별 요청 6건(각 900단위)으로 넣는다. 전체 이력은 후속 (O4) | 화면은 추이 24개월 + 집계 12개월이다. API 당 약 900단위, 최대 2천 회 호출이라 하루에 끝난다. **실행 전에 범위·예상 호출 수를 보여 주고 확인받는다** (CLAUDE.md) |
| D13 | 테스트는 **실제 응답 XML 픽스처 + `MockRestServiceServer` + 실제 PostgreSQL**. CI 에서 실제 API 는 부르지 않는다 | CI 에 인증키가 없다. 상태 전이·SQL 은 실제 DB 로 검증한다 (컨벤션 §14) |
| D14 | `spring-boot-starter-batch` → **`spring-boot-starter-batch-jdbc`** 로 바꿔 JobRepository 를 DB(V2 메타 테이블)에 둔다. actuator + webmvc 를 넣고 `web-application-type: none` 을 해제한다. **포트는 `server.port: 8081` 하나** (구현 시 변경: management 포트만 따로 열면 앱 포트가 기본 8080 으로 같이 열려 api 와 겹친다) | SDD-006 O1·O2 해소. Boot 4 의 `starter-batch` 에는 JDBC JobRepository 자동 구성이 없다 |
| D15 | 스케줄러 스레드 풀은 **2개**. 폴링이 긴 백필을 실행하는 동안에도 04:00 정기 요청 등록이 막히지 않는다. 시간대는 **Asia/Seoul** | 기본 풀(1개)이면 폴링 스레드가 Job 을 끝낼 때까지 cron 이 밀린다 |
| D16 | batch SQL 은 **MyBatis XML 매퍼**로 쓴다 (2026-12-14, `JdbcTemplate` + `CollectSql` 에서 전환). `CollectMapper`(`@Mapper`) + `resources/mapper/collect/CollectMapper.xml`, **서비스가 매퍼를 직접 호출**한다(리포지토리 계층 없음). raw 적재는 `<foreach>` **다중 VALUES 한 문장**(페이지 1,000행), 테이블·컬럼은 `MolitApiType` 값으로 `${}` 치환. `VARCHAR[]`·`yyyyMM` 은 TypeHandler(`MolitApiTypeListTypeHandler`, `StringListTypeHandler`, `YearMonthTypeHandler`)를 매퍼에 명시. `… RETURNING` 은 `<select flushCache="true">` | SQL 을 자바 문자열 상수에서 분리하고, 종류별 raw 컬럼 같은 동적 SQL·결과 매핑을 XML 에 선언한다. 다중 VALUES 는 1,000행 × 최대 27개(APT_RENT 25필드 + 2) = 27,000 파라미터로 PostgreSQL 한도(65,535) 안이다. `num-of-rows` 를 약 2,400 넘게 올리면 한도를 넘으므로 그때는 나눠 넣는다. 메타 테이블(`batch_*`)은 Spring Batch 가 그대로 다룬다 |

---

## 4. 테이블

### 4.1 `raw.collect_request` — 수집 요청 (신규)

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| collect_request_id | BIGINT IDENTITY | PK | API `requestId` |
| source | VARCHAR(20) | NOT NULL, CHECK IN ('MANUAL','SCHEDULED') | 수동(실행 인자·2차 관리자 API) / 정기 |
| status | VARCHAR(20) | NOT NULL DEFAULT 'PENDING', CHECK IN ('PENDING','RUNNING','DONE','FAILED') | |
| data_types | VARCHAR(20)[] | NOT NULL, CHECK 6종 코드의 부분집합, 비어 있지 않음 | `api_type` 코드 |
| sgg_cds | VARCHAR(5)[] | NOT NULL, 비어 있지 않음 | 등록 시 펼친 구 목록 (D2) |
| from_ym | VARCHAR(6) | NOT NULL | YYYYMM |
| to_ym | VARCHAR(6) | NOT NULL, CHECK `from_ym <= to_ym` | YYYYMM |
| reason | VARCHAR(200) | | 요청 사유 |
| unit_count | INTEGER | NOT NULL | 종류 수 × 구 수 × 개월 수 |
| batch_job_execution_id | BIGINT | | Spring Batch 실행 ID (FK 미설정) |
| error_message | TEXT | | 요청 단위 실패 사유 (한도 초과, 재기동 중단 등) |
| requested_at | TIMESTAMPTZ | NOT NULL DEFAULT now() | |
| started_at | TIMESTAMPTZ | | |
| finished_at | TIMESTAMPTZ | | |

인덱스
- `ix_collect_request_pending (requested_at) WHERE status = 'PENDING'` — 폴링
- `ix_collect_request_active (status) WHERE status IN ('PENDING','RUNNING')` — 겹침 검사

성공·실패 단위 수(API 6.2·6.3 의 `successCount`, `failedCount`)는 저장하지 않고 `collect_job` 에서 센다.

### 4.2 `raw.collect_job` — 변경

| 컬럼 | 타입 | 제약 | 설명 |
|---|---|---|---|
| collect_request_id | BIGINT | FK → raw.collect_request, NULL 허용 | 이 단위를 실행한 요청. 기존 행은 NULL |

인덱스 `ix_collect_job_request (collect_request_id)` 추가. 2단계에서 `core_loaded_count` 추가 (V22, §10.5). 나머지는 SDD-001 §5.2 그대로 (한 job = 한 단위의 모든 페이지, `loaded_count <> total_count` 면 FAILED).

### 4.3 마이그레이션

| 버전 | 파일 | 내용 |
|---|---|---|
| V21 | `V21__create_collect_request.sql` | `raw.collect_request`, `raw.collect_job.collect_request_id` + 인덱스, 한글 주석 |

SDD-002 의 V14~V20 다음 번호다.

---

## 5. 요청 처리 규칙

### 5.1 등록 검증 (수동·정기 공통, API 6.1 과 같음)

| 검증 | 실패 시 |
|---|---|
| `data_types` 가 6종 코드 안에 있고 비어 있지 않다 | 거절 (2차 API: `COMMON-001`) |
| `sgg_cds` 가 `core.region` 에 있다. 생략하면 `collect_enabled = true` 구 전체 | 거절 (`COMMON-001`) |
| `from_ym ≤ to_ym ≤ 이번 달(KST)`, `from_ym` 이 요청한 종류들의 제공 시작월 이후 | 거절 (`COMMON-001`) |
| `unit_count ≤ 1,000` (설정 `max-units-per-request`). **수동 요청만** (정기는 D5) | 거절 (`COLLECT-002`) |
| PENDING/RUNNING 요청과 겹치지 않는다: `data_types && ? AND sgg_cds && ? AND from_ym <= ?to AND to_ym >= ?from` | 수동: 거절 (`COLLECT-003`) / 정기: 건너뛰고 warn (D6) |

### 5.2 단위 펼치기와 순서

`data_types`(6종 코드 순서) → `sgg_cds`(오름차순) → 월(오래된 달부터). 단위마다 `collect_job` 1행.

### 5.3 단위 수집 (Tasklet `execute()` 1회)

1. `collect_job` INSERT (`RUNNING`, `collect_request_id`) → 커밋
2. 1페이지 호출 → `resultCode`, `totalCount` 확인 → 페이지 수 = `ceil(totalCount / 1000)`
3. 페이지마다 파싱 → `item_no = (pageNo-1) × 1000 + 페이지 내 순번` → raw 다중 VALUES INSERT (D16) → 커밋
4. `loaded_count == total_count` 면 `SUCCESS`, 아니면 `FAILED`. `page_count`, `result_code/msg`, `finished_at` 기록
5. info 로그: `[{api_type} {lawd_cd} {deal_ymd}] 총 {}건 중 {}건 적재 ({}페이지)`
6. 단위가 남았으면 `CONTINUABLE`, 없으면 `FINISHED`

`totalCount = 0` 이면 페이지 없이 `SUCCESS`(0건)다.

### 5.4 요청 마무리

- 모든 단위가 `SUCCESS` → `DONE`, 하나라도 `FAILED` 또는 한도 초과 중단 → `FAILED`
- `finished_at`, `batch_job_execution_id` 기록

---

## 6. API 호출

| 항목 | 값 |
|---|---|
| 경로 | `MolitApiType` enum (SDD-002 §2.1). 연립다세대 매매는 `RTMSDataSvcRHTrade2` |
| 인증키 | 종류별 `.env` 키 (`DATA_GO_KR_{APT_BRG\|APT_RENT\|RH_TRADE\|RH_RENT\|OFFI_TRADE\|OFFI_RENT}_SERVICE_KEY`) |
| URI | `UriComponentsBuilder` + `build(true)` — **Encoding 키를 다시 인코딩하지 않는다** (컨벤션 §12) |
| 파라미터 | `serviceKey, LAWD_CD, DEAL_YMD, pageNo, numOfRows=1000` |
| 타임아웃 | connect 5초, read 30초 |
| 재시도 | 타임아웃·연결 오류·5xx 에 1s / 2s / 4s 백오프, 최대 3회 (D8) |
| 한도 초과 | 게이트웨이 오류 응답(`OpenAPI_ServiceResponse` 의 `returnReasonCode = 22`)도 파싱한다 → 요청 중단 (D9, O1) |

### 6.1 `MolitApiType`

| 속성 | 예 (`RH_TRADE`) |
|---|---|
| `code` | `RH_TRADE` |
| `path` | `/RTMSDataSvcRHTrade2/getRTMSDataSvcRHTrade2` |
| `serviceKeyProperty` | `DATA_GO_KR_RH_TRADE_SERVICE_KEY` |
| `rawTable` | `raw.molit_rh_trade_raw` |
| `fields` | `sggCd→sgg_cd, umdNm→umd_nm, mhouseNm→mhouse_nm, …` (SDD-002 §5.2 순서) |
| `startYm` | 제공 시작월 (아파트 매매 `200601`, 전월세 `201101`, 빌라·오피스텔은 O2 측정 후) |

INSERT 는 `CollectMapper.xml` 의 `insertRawItems` 가 `rawTable`·`columns` 로 만든다 (D16).

---

## 7. 수동 요청 (실행 인자)

```bash
# 상주 batch 가 떠 있는 상태에서, 다른 터미널에서 요청만 등록하고 종료
./gradlew :ziplog-batch:bootRun --args='--collect.request=APT_TRADE,APT_RENT:11680:2024-01:2024-12 --collect.reason=재수집'
./gradlew :ziplog-batch:bootRun --args='--collect.request=ALL:ALL:2023-12:2026-11'   # 종류·구 전체 (단위 한도 확인)
```

- 형식: `{종류 콤마|ALL}:{법정동코드 5자리 콤마|ALL}:{시작 yyyy-MM}:{끝 yyyy-MM}` (법정동코드 앞 5자리 = 시군구 단위, API `LAWD_CD`)
- 출력: `requestId`, `unitCount`, 예상 호출 수(단위 수 × 평균 페이지). 검증 실패 시 사유를 출력하고 종료 코드 1
- 이 모드에서는 스케줄러·폴링·웹을 켜지 않는다 (D7). Flyway migrate 는 평소처럼 돈다

---

## 8. 설정

```yaml
# ziplog-batch application.yaml (구현)
spring:
  batch:
    jdbc:
      initialize-schema: never        # 메타 테이블은 Flyway V2
    job:
      enabled: false                  # 기동 시 Job 자동 실행 안 함
  task:
    scheduling:
      pool:
        size: 2                       # D15
server:
  port: 8081                          # D14. web-application-type: none 은 지웠다
management:
  endpoints:
    web:
      exposure:
        include: health
ziplog:
  collect:
    worker-enabled: true              # 수동 등록 모드(--collect.request)에서는 false 로 바뀐다
    base-url: https://apis.data.go.kr/1613000
    num-of-rows: 1000
    poll-delay: 60s
    poll-initial-delay: 10s
    zone: Asia/Seoul
    daily-cron: "0 0 4 * * *"
    daily-months: 3
    monthly-months: 12               # 매월 1일
    max-units-per-request: 1000      # 수동 요청만
    retry:
      max-retries: 3                 # 첫 호출 뒤 재시도 횟수 (1s / 2s / 4s)
      initial-backoff: 1s
    timeout:
      connect: 5s
      read: 30s
```

```yaml
# MyBatis (D16)
mybatis:
  mapper-locations: classpath:mapper/**/*.xml
  type-aliases-package: com.ziplog.batch.collect.dto,com.ziplog.batch.collect.mapper,com.ziplog.batch.common.mybatis
  configuration:
    map-underscore-to-camel-case: true
```

인증키는 루트 `.env` 에서 읽는다 (TRD A13).

---

## 9. 클래스 구성 (`com.ziplog.batch.collect`)

| 클래스 | 역할 |
|---|---|
| `MolitApiType` | 종류 enum (§6.1) |
| `MolitApiConstants` | `NUM_OF_ROWS` 등 상수 |
| `MolitApiClient` | `RestClient` 호출, URI 생성, 재시도, 한도 초과 판별 |
| `MolitXmlParser` | StAX 파서 → `MolitPage(resultCode, resultMsg, totalCount, items)` |
| `CollectRequestService` | 등록 검증·겹침 검사·단위 펼치기, 상태 전이 (PENDING → RUNNING → DONE/FAILED) |
| `CollectRequestPoller` | `@Scheduled(fixedDelay)` 폴링 → `JobOperator` 로 `collectJob` 실행 |
| `CollectScheduler` | `@Scheduled(cron)` 정기 요청 등록 (D5·D6) |
| `CollectRequestCommand` | `ApplicationRunner`. `--collect.request` 등록 모드 (D7) |
| `CollectJobConfig` | `collectJob`, `collectStep` |
| `CollectUnitTasklet` | 단위 하나 수집 (§5.3) |
| `CollectMapper` | MyBatis `@Mapper`: 요청·`collect_job` 상태, raw 다중 VALUES INSERT. SQL 은 `resources/mapper/collect/CollectMapper.xml` (D16) |
| `MolitApiTypeListTypeHandler`, `StringListTypeHandler`, `YearMonthTypeHandler` | `data_types`·`sgg_cds` 배열, `from_ym`·`to_ym` (`yyyyMM`) 변환 |
| `CollectStartupRecovery` | 기동 시 RUNNING 정리 (D10). `SmartInitializingSingleton` 이라 Flyway 적용 뒤, 스케줄러 시작 전에 돈다 |
| `CollectUnitService` | 단위 하나 수집 (§5.3). `collect_job` 상태·페이지 적재를 `REQUIRES_NEW` 로 바로 커밋 (D4) |
| `CollectJobListener` | Job 시작 시 `batch_job_execution_id` 기록, 종료 시 요청 DONE / FAILED (§5.4) |
| `MolitPage`, `CollectProperties` | 응답 한 페이지 / `ziplog.collect` 설정 |

구현 패키지: `collect.{client, command, dto, job, mapper, scheduler, service}`, `common.{config, exception, mybatis}`. 폴링·정기 수집·기동 정리는 `ziplog.collect.worker-enabled=true`(상주 모드)에서만 켜진다. 수동 등록 모드는 이 값을 false 로 바꾸므로 **돌고 있는 상주 batch 의 RUNNING 요청을 건드리지 않는다**.

로깅 AOP 는 batch 에 두지 않는다 (TRD A12). 단위마다 건수 로그만 남긴다.

---

## 10. 2단계 — 정제 (raw → core)

**구현 완료** (V22, 2026-12-14). 결정 D17~D25. 테이블 정의는 SDD-002 §5.3~5.5, 교체 단위는 SDD-002 §6·D11 을 따른다.

### 10.1 실행 구조

```mermaid
sequenceDiagram
    participant POL as 폴링
    participant JOB as collectJob
    participant DB as PostgreSQL

    POL->>JOB: JobOperator.start(collectJob, requestId)
    JOB->>DB: collectStep — 단위 수집 (§5.3)
    Note over JOB: collectStep COMPLETED 일 때만
    loop 반영 대기 단위 (api_type → 구 → 월)
        JOB->>DB: 대상 job = 단위의 최신 SUCCESS job
        Note over JOB,DB: 트랜잭션 하나 (REQUIRES_NEW)
        JOB->>DB: core.building upsert (자연키)
        JOB->>DB: DELETE core.{trade|rent} (house_type, 구, 월)
        JOB->>DB: INSERT … SELECT FROM raw.molit_…_raw
        JOB->>DB: collect_job.core_applied_at · core_loaded_count
    end
    JOB->>DB: 요청 DONE / FAILED (§5.4)
```

- **반영 대기 단위**: `status = 'SUCCESS' AND core_applied_at IS NULL` 인 `collect_job` 이 하나라도 있는 `(api_type, lawd_cd, deal_ymd)`. 이번 요청의 단위만이 아니라 남아 있던 것 전부다 (인덱스 `ix_collect_job_pending`)
- 순서: `api_type` → `lawd_cd` → `deal_ymd` (문자열 순: `APT_RENT` → `APT_TRADE` → `OFFI_*` → `RH_*`). 진행 위치는 ExecutionContext 에 마지막 단위 키(`APT_TRADE:11680:202410`)로 둔다

### 10.2 설계 결정

| ID | 결정 | 근거 |
|---|---|---|
| D17 | 정제는 `collectJob` 의 두 번째 Step **`coreLoadStep`**(Tasklet)이다. `collectStep` 이 COMPLETED 일 때만 돈다 (단위 FAILED 가 있어도 Step 은 COMPLETED, §5.3). 대상은 이번 요청 단위가 아니라 **반영 대기 단위 전부** | 수집 직후 화면에 반영되고 실행 경로가 하나다 (TRD A10). 한도 초과(D9)로 `collectStep` 이 FAILED 면 `coreLoadStep` 을 건너뛰고, 그때까지 받은 단위는 다음 요청의 `coreLoadStep` 이 반영한다 |
| D18 | 반영 단위 = 수집 단위. 단위의 **최신 SUCCESS job**(`finished_at DESC, collect_job_id DESC`)만 core 에 교체 적재하고, 같은 단위의 다른 대기 job 은 `core_applied_at` 만 채운다(`core_loaded_count` NULL). 최신 SUCCESS 가 이미 반영돼 있으면 표시만 한다 | SDD-001 D5·§6. 옛 스냅샷이 새 스냅샷을 덮지 않는다 |
| D19 | **단위 하나 = 트랜잭션 하나** (`REQUIRES_NEW`): building upsert → `apt_seq`·`road_nm` 채우기 → core DELETE → INSERT … SELECT → `collect_job` 반영 표시. `execute()` 한 번에 단위 하나, 진행 위치는 ExecutionContext 의 마지막 단위 키(keyset) | 교체가 원자적이라 화면이 반쯤 지워진 달을 보지 않는다. 실패한 단위는 대기로 남고 커서는 그 단위를 지나간다 |
| D20 | 변환은 **SQL `INSERT … SELECT`** (MyBatis XML, D16). 변환식은 `<sql>` 조각으로 모아 6종이 함께 쓴다. **DB 함수는 만들지 않는다** | 행마다 Java 로 바꾸는 chunk 보다 빠르고 규칙이 SQL 한 곳에 모인다. 규칙을 바꿀 때 마이그레이션 없이 코드만 바꾼다 |
| D21 | 문자열 → 숫자·날짜는 **`CASE` 로 형식을 먼저 확인한 뒤** 캐스팅한다. 필수 값(§10.4 "행 제외")이 변환 불가면 그 행을 넣지 않고, 선택 값은 NULL 로 넣는다 | PostgreSQL 은 `WHERE`·`AND` 의 평가 순서를 보장하지 않는다. 정규식 조건과 캐스팅을 `AND` 로 나란히 두면 잘못된 행에서 캐스팅 오류로 단위 전체가 실패한다. `CASE` 는 순서를 보장한다 |
| D22 | `raw.collect_job.core_loaded_count`(V22)에 core 적재 건수를 남긴다. `loaded_count − core_loaded_count` = 변환 불가로 버린 행. 0 보다 크면 warn 로그 | 버린 행의 원문은 raw 에 남아 있어 다시 조회하면 된다. 행 단위 오류 테이블은 두지 않는다 |
| D23 | 단위 반영 중 SQL 오류는 **그 단위만 롤백**하고 다음 단위로 간다. 실패 단위가 하나라도 있으면 Step 끝에서 `COLLECT-004` 예외 → Job FAILED → 요청 FAILED (`정제 실패 단위 N개`) | 수집 D8 과 같은 격리. 실패 단위는 대기로 남아 다음 `coreLoadStep` 이 다시 시도한다 |
| D24 | `core.building` 행은 지우지 않는다. 교체로 거래가 없어진 건물도 남긴다 | 자연키 마스터다 (SDD-002 D5). `buildingId` 가 바뀌지 않아야 화면 링크가 유지된다 |
| D25 | 정제 규칙을 바꾸면 대상 단위 최신 SUCCESS job 의 `core_applied_at` 을 NULL 로 되돌린다 → 다음 `coreLoadStep` 이 다시 적재한다. **재정제 전용 명령은 만들지 않는다** (O6) | raw 가 원본이라 core 는 언제든 다시 만든다 (SDD-001 D1). 다음 요청(늦어도 다음 날 04:00 정기 수집)에 반영된다 |

### 10.3 단위 반영 (트랜잭션 하나)

`api_type` 이 raw 테이블, core 테이블, `house_type`, 건물명 컬럼을 정한다 (SDD-002 §6). 파라미터는 대상 job 의 `collect_job_id`, `lawd_cd`, `deal_ymd`.

1. **대상 job**: 단위의 최신 SUCCESS job. 이미 반영됐으면 4~6 을 건너뛰고 7 만
2. **building upsert**: 대상 job 의 유효 행(§10.4)에서 자연키별 한 행(`item_no` 가 가장 작은 행)을 골라 `INSERT … ON CONFLICT (house_type, sgg_cd, umd_nm, jibun, building_nm) DO UPDATE`
   - 새 행은 `apt_seq` 없이 넣는다 (`ON CONFLICT` 는 자연키 하나만 처리하므로 `apt_seq` UNIQUE 위반을 피한다)
   - 기존 행: `first_seen_ym = LEAST`, `last_seen_ym = GREATEST`, `build_year`·`bjd_cd` 는 NULL 일 때만 채운다, `updated_at = now()`
3. **`apt_seq`·`road_nm`** (APT_RENT 만): NULL 인 건물에만 채운다. `apt_seq` 는 다른 건물이 이미 쓰거나, 단위 안에서 한 값이 여러 자연키에 나오면 채우지 않는다 (SDD-001 §5.7)
4. **DELETE** `core.{trade|rent}` `WHERE house_type = ? AND sgg_cd = ? AND deal_date >= 월초 AND deal_date < 익월초` (SDD-002 D11)
5. **INSERT … SELECT** `FROM raw.molit_…_raw r JOIN core.building b ON 자연키 LEFT JOIN core.legal_dong` `WHERE r.collect_job_id = ?` + 유효 행 조건
6. 대상 job: `core_applied_at = now()`, `core_loaded_count = 5 의 건수`
7. 같은 단위의 다른 대기 job: `core_applied_at = now()` 만
8. info 로그 `[{api_type} {lawd_cd} {deal_ymd}] raw {}건 → core {}건`, 버린 행이 있으면 warn

### 10.4 변환 규칙

공백 = `trim` 후 빈 문자열. 날짜 `yy.MM.dd` 는 `20yy` 로 본다 (수집 범위가 2006년 이후, SDD-001 D13).

**공통 (trade·rent)**

| core 컬럼 | raw | 규칙 | 변환 불가·공백 |
|---|---|---|---|
| `house_type` | (`api_type`) | `APT_*` → APT, `RH_*` → VILLA, `OFFI_*` → OFFICETEL | — |
| `sgg_cd` | `sgg_cd` | 대상 job 의 `lawd_cd`. raw 값이 다르면 | 행 제외 |
| `umd_nm` | `umd_nm` | trim | 행 제외 |
| (`building_nm`) | `apt_nm` / `mhouse_nm` / `offi_nm` | trim | 행 제외 |
| (`jibun`) | `jibun` | trim | `''` |
| `building_id` | | 위 자연키로 `core.building` 조인 | — |
| `bjd_cd` | | `core.legal_dong` `level = 'UMD'` 이고 `(sgg_cd, umd_nm)` 같은 행 | NULL |
| `deal_ym` | | 대상 job 의 `deal_ymd` | — |
| `deal_date` | `deal_year`·`deal_month`·`deal_day` | 날짜. **`deal_ym` 과 같은 달이어야 한다** (다른 달이면 교체 범위 밖에 남아 중복이 생긴다) | 행 제외 |
| `exclu_use_ar` | `exclu_use_ar` | `NUMERIC(8,2)`, 둘째 자리 반올림 (SDD-002 O4) | 행 제외 |
| `floor` | `floor` | 정수. 음수 = 지하 (빌라 실측 `-1`) | NULL |
| `build_year` | `build_year` | 정수 | NULL (오피스텔 전월세 실측 공백 5건) |
| `collect_job_id`·`raw_id` | | 출처 | — |

**매매 (`core.trade`)**

| core 컬럼 | raw | 규칙 | 변환 불가·공백 |
|---|---|---|---|
| `deal_amount` | `deal_amount` | 콤마 제거, 만원 | 행 제외 |
| `dealing_gbn`·`sler_gbn`·`buyer_gbn`·`estate_agent_sgg_nm` | 같은 이름 | trim | NULL |
| `rgst_date` | `rgst_date` | `yy.MM.dd` (APT·VILLA. 오피스텔 raw 에는 컬럼이 없다) | NULL |
| `is_canceled` | `cdeal_type` | `'O'` 이면 TRUE | FALSE |
| `cancel_date` | `cdeal_day` | `yy.MM.dd` | NULL |
| `apt_dong` | `apt_dong` | APT 만. trim | NULL |
| `is_land_leasehold` | `land_leasehold_gbn` | APT 만. `'Y'` 이면 TRUE, 아니면 FALSE. 다른 유형은 NULL | — |

**전월세 (`core.rent`)**

| core 컬럼 | raw | 규칙 | 변환 불가·공백 |
|---|---|---|---|
| `deposit`·`monthly_rent` | 같은 이름 | 콤마 제거, 만원 | 행 제외 |
| `rent_type` | | `monthly_rent = 0` → JEONSE, 아니면 WOLSE | — |
| `contract_type` | `contract_type` | `신규` → NEW, `갱신` → RENEWAL | NULL (SDD-002 O2) |
| `contract_start_ym`·`contract_end_ym` | `contract_term` | `yy.MM~yy.MM` → `20yyMM` 두 개. `~yy.MM` 은 시작 NULL (실측 아파트 39건) | NULL (실측 아파트 75건) |
| `is_rr_right_used` | `use_rr_right` | `사용` → TRUE, `contract_type` 이 있고 미사용 → FALSE, `contract_type` 공백 → NULL (SDD-001 §5.7) | — |
| `pre_deposit`·`pre_monthly_rent` | 같은 이름 | 콤마 제거, 만원 | NULL |

**건물 (`core.building`)** — 자연키 `(house_type, sgg_cd, umd_nm, jibun, building_nm)` 는 위 규칙 그대로

| 컬럼 | 규칙 |
|---|---|
| `bjd_cd` | 위와 같은 매칭. 기존 값이 NULL 일 때만 채운다 |
| `build_year` | 최초 관측값. 기존 값이 NULL 일 때만 채운다 |
| `road_nm`·`apt_seq` | APT_RENT 만 (§10.3-3) |
| `first_seen_ym`·`last_seen_ym` | `deal_ym` 의 최소·최대 |

### 10.5 테이블 변경 (V22)

| 테이블 | 변경 |
|---|---|
| `raw.collect_job` | `core_loaded_count INTEGER` 추가 — core 적재 건수 (D22). NULL 이면 미반영이거나, 최신 job 이 아니라 표시만 한 job |

SDD-001 §5.2 에 반영하고 ERD 를 재생성한다.

### 10.6 클래스 구성

| 클래스 | 역할 |
|---|---|
| `MolitApiType` | `houseType`, `buildingNameColumn`, `trade`(매매 여부), `coreTable` 을 더한다 |
| `CoreLoadMapper` + `mapper/collect/CoreLoadMapper.xml` | 반영 대기 단위 조회, building upsert, `apt_seq` 채우기, core DELETE·INSERT, 반영 표시. 변환식은 `<sql>` 조각 (D20) |
| `CoreLoadService` | 단위 하나 반영 (§10.3). `REQUIRES_NEW` 트랜잭션, 실패하면 롤백 후 결과만 돌려준다 (D23) |
| `CoreLoadTasklet` | `coreLoadStep`. `execute()` 한 번에 단위 하나, keyset 커서, 끝에서 실패 단위 수 확인 (D19·D23) |
| `CollectJobConfig` | `collectStep → coreLoadStep` |
| `ErrorCode.COLLECT_CORE_LOAD_FAILED` | `COLLECT-004` "core 반영에 실패한 수집 단위가 있습니다." (batch 내부, HTTP 응답에는 쓰지 않는다) |

### 10.7 범위 밖

- raw 보존 정책 실행 (SDD-001 §7: 최신 SUCCESS 외 30일 후 삭제) → 후속. 지금은 raw 가 쌓이기만 한다
- 화면 기준일(`/api/meta` 의 `dataDate`) 정의 → SDD-004
- 재정제 전용 명령 (D25, O6)

---

## 11. 수용 기준 (구현 시 확인)

- [x] `./gradlew build` 통과. 파서 6종 픽스처, 페이징·`item_no`, 재시도, 한도 초과 중단, 단위 FAILED 후 계속, 등록 검증·겹침 거절, 정기 요청 건너뛰기, 기동 시 RUNNING 정리 테스트 (batch 30개. 테스트는 로컬 적재 DB 와 따로 `ziplog_batch_test` 를 자동 생성해 쓴다)
- [x] 빈 DB 에서 V1~V21 적용, `collectJob` 실행 시 Spring Batch 메타 테이블(V2)에 실행이 기록된다 (SDD-006 O1, SDD-001 §10 미체크 항목 해소) — 테스트 DB·로컬 DB 모두 `batch_job_execution` COMPLETED 확인
- [x] `:ziplog-batch:bootRun` 이 상주하고 `GET localhost:8081/actuator/health` 가 `UP`
- [x] 로컬 실측: 강남구 2024-10 6종 요청 → `collect_job` 6행 SUCCESS, `loaded_count = total_count`, 신규 4종 건수가 SDD-002 §2.1 실측(44 / 581 / 86 / 289)과 같다 (§11.1)
- [x] MyBatis 전환 (D16, 2026-12-14): batch 테스트 30개 통과. 로컬 실측 `--collect.request=APT_TRADE:11680:2024-10:2024-10` → 요청 DONE, `collect_job` SUCCESS 305/305건, `item_no` 1~305, 배열·`from_ym` 저장값 확인
- [x] 2단계 정제 (§10): `CoreLoadIntegrationTest` 6개 (batch 테스트 36개 전부 통과). 6종 수집 → `coreLoadStep` 후 core 행 수 = raw 행 수 − 버린 행, 변환 규칙별 값 (해제·등기일·없는 날짜·계약기간 3형식·지하층·공백 지번/`build_year`·JEONSE/WOLSE·NEW/RENEWAL·면적 반올림)
- [x] 같은 단위를 두 번 수집하면 최신 스냅샷만 core 에 있고, 둘 다 대기면 옛 job 은 `core_applied_at` 만 채워진다 (재정제 D25 포함)
- [x] APT 교체가 같은 구·월의 VILLA 행을 지우지 않는다
- [x] 매매·전월세가 같은 자연키면 건물 행 하나를 쓰고, `apt_seq`·`road_nm` 이 채워진다. `apt_seq` 충돌 시 채우지 않는다. 같은 주소·이름의 오피스텔은 다른 건물
- [x] 변환 불가 행(금액 형식·다른 달·다른 구)은 제외되고 `core_loaded_count` 와 warn 로그로 남는다
- [x] 한 단위 반영이 실패하면 building 까지 롤백되고, 다른 단위는 반영, 요청은 FAILED (`COLLECT-004`)
- [x] 로컬 실측: 강남구 2024-10 6종 (§11.2)
- [ ] 백필 36개월: 실행 전 확인받고 실행, 종류별 단위 수·호출 수·소요 시간·FAILED 단위를 이 문서에 기록
- [ ] 정기 수집이 04:00 에 요청을 만들고 처리된다 (cron 을 앞당겨 로컬 확인) — **미검증**. 등록 규칙(1일 12개월·그 외 3개월·겹침 건너뛰기)은 통합 테스트로만 확인. 실제로 돌리면 약 450단위를 호출하므로 백필과 함께 확인받고 실행

### 11.1 로컬 실측 (2026-12-11)

`--collect.request=ALL:11680:2024-10:2024-10` 로 등록 → 상주 batch 폴링이 실행. 요청 1건 DONE, Job 실행 1건 COMPLETED, 소요 약 2초, **API 호출 7회**.

| api_type | total_count | 페이지 | loaded_count |
|---|---|---|---|
| `APT_TRADE` | 305 | 1 | 305 |
| `APT_RENT` | 1,730 | 2 | 1,730 |
| `RH_TRADE` | 44 | 1 | 44 |
| `RH_RENT` | 581 | 1 | 581 |
| `OFFI_TRADE` | 86 | 1 | 86 |
| `OFFI_RENT` | 289 | 1 | 289 |

- 6종 모두 raw 컬럼에 없는 응답 필드가 없었다 (D11 warn 0건)
- 등록 모드: 알 수 없는 종류 → `COMMON-001`, 종료 코드 1. 진행 중 요청과 겹침 → `COLLECT-003`

### 11.2 로컬 실측 — 2단계 정제 (2026-12-14)

§11.1 로 받아 둔 강남구 2024-10 raw (6종, 아파트 매매는 스냅샷 2개)를 API 호출 없이 반영했다.

| api_type | raw (`loaded_count`) | core (`core_loaded_count`) | 버린 행 |
|---|---|---|---|
| `APT_TRADE` | 305 | 305 | 0 (옛 스냅샷 job 은 표시만, `core_loaded_count` NULL) |
| `APT_RENT` | 1,730 | 1,730 | 0 |
| `RH_TRADE` | 44 | 44 | 0 |
| `RH_RENT` | 581 | 581 | 0 |
| `OFFI_TRADE` | 86 | 86 | 0 |
| `OFFI_RENT` | 289 | 289 | 0 |

- `bjd_cd` 매칭 **100%** (거래·건물 모두). 해제 거래 APT 17 / VILLA 2 / OFFICETEL 4
- 건물 APT 331 (`apt_seq`·`road_nm` 309, 매매·전월세 공유 110) / VILLA 469 / OFFICETEL 107 (`build_year` 공백 1)
- 아파트 전월세 `contract_type`: NEW 1,134 (시작월 없는 `~yy.MM` 39) / RENEWAL 520 / NULL 76 (`contract_term` 공백 75)

---

## 12. 다른 문서 반영

| 문서 | 반영 내용 | 시점 |
|---|---|---|
| `docs/sdd/README.md` | 003 행, 해야 할 일 | 이 문서와 함께 |
| `docs/sdd/001-db-modeling.md` D13 | 초기 백필은 최근 36개월, 전체 이력은 후속 | 이 문서와 함께 |
| `docs/sdd/006-multi-module.md` O1·O2 | SDD-003 D14 에서 해소 예정 | 이 문서와 함께 |
| `docs/API.md` API-O13, §6.1 | 요청 테이블 = `raw.collect_request` (§4), `requestId = collect_request_id` | 이 문서와 함께 |
| `CLAUDE.md`, `README.md` | batch 가 상주 프로세스로 바뀜, 수동 요청 명령, actuator 포트 | 반영 (구현 시) |
| `docs/erd` | 재생성 (`raw.collect_request`) | 반영 (구현 시) |
| `CLAUDE.md`, `README.md`, TRD A7·A8, 컨벤션 §1·§2·§11·§12·§14 | batch SQL 을 MyBatis 로 (D16) | 반영 (2026-12-14) |
| `CLAUDE.md`, `README.md`, SDD-001 §5.2, `docs/erd` | 2단계 정제 구현, V22 `core_loaded_count` | 반영 (2026-12-14) |

---

## 13. 열린 이슈

| ID | 이슈 | 현재 | 해소 시점 |
|---|---|---|---|
| O1 | 일일 한도 초과 응답 형식 (게이트웨이 XML `returnReasonCode=22` 인지, HTTP 429 인지) | 둘 다 한도 초과로 본다 (D9) | 실제로 한도에 걸릴 때 응답을 저장해 픽스처로 추가 |
| O2 | 빌라·오피스텔 제공 시작월 (SDD-002 O3) | `startYm` 미정. 36개월 백필에는 영향 없음 | 전체 이력 백필 전에 몇 번의 호출로 측정 |
| O3 | 거래가 없는 달의 응답 (`resultCode=000, totalCount=0` 인지 다른 코드인지) | 아파트는 `000` / 0건 (SDD-001 §2) | 신규 4종을 작은 구·옛날 달로 확인 |
| O4 | 전체 이력 백필 범위·일정 | 후속 (D12) | 화면에 장기 추이가 필요해질 때 |
| O5 | 2단계 정제 설계 (§10) | **결정 (2026-12-14)**: D17~D25 | 종결 |
| O6 | 재정제 전용 명령 (정제 규칙 변경 시 core 다시 만들기) | `core_applied_at` 을 NULL 로 되돌려 다음 `coreLoadStep` 에 맡긴다 (D25) | 규칙 변경이 잦아지거나 즉시 반영이 필요해질 때 실행 인자 명령 추가 |
