# TRD. ziplog 기술 요구사항

| 항목 | 내용 |
|---|---|
| 상태 | Draft (아키텍처 결정 절만 작성) |
| 작성일 | 2026-11-29 |
| 범위 | 서버(API·배치) 모듈 구성, 실행 단위, 앱 간 연동 방식 |
| 스택 | BE: Spring Boot 4.2 / Batch: Spring Batch + MyBatis / FE: React + Tailwind CSS / DB: PostgreSQL 17 + Flyway |
| 관련 문서 | DB 설계 `docs/sdd/001-db-modeling.md`, ERD `docs/erd/README.md`, 코딩 컨벤션 `docs/conventions/coding-style.md` |

---

## 1. 아키텍처 결정

### 1.1 요약

API 서버와 수집 배치는 **같은 레포에 두고, 모듈과 실행 앱은 나눈다.**

```
ziplog-FE/                  React + Tailwind CSS (별도 레포)

ziplog-BE/                  이 레포 (Gradle 멀티모듈)
├── ziplog-db               Flyway 마이그레이션 SQL 만 (실행 코드 없음)
├── ziplog-api              실행 앱: Web MVC + JPA. 조회 API
└── ziplog-batch            실행 앱: Spring Batch 상주 프로세스 + MyBatis. 수집·정제·집계
```

```mermaid
flowchart LR
    FE[ziplog-FE<br/>React] -->|HTTP /api/*| API[ziplog-api]
    API -->|SELECT core·mart| DB[(PostgreSQL)]
    API -->|INSERT 재수집 요청| DB
    BATCH[ziplog-batch] -->|1분 폴링 · 상태 갱신| DB
    BATCH -->|raw → core → mart 쓰기| DB
    BATCH -->|Flyway migrate| DB
    BATCH -->|RestClient| MOLIT[국토교통부 실거래가 API]
```

- **같은 레포인 이유**: 두 앱이 같은 DB 스키마와 Flyway 마이그레이션을 공유한다. 레포를 나누면 스키마 버전을 맞추는 비용만 생긴다.
- **실행 앱을 나누는 이유**: 배치 배포·실패·장시간 실행이 조회 API 가용성에 영향을 주지 않는다.
- **나눌 수 있는 이유**: 수집 데이터를 쓰는 주체가 batch 하나라서(A4), 두 앱이 공유하는 것은 스키마뿐이고 로직은 없다.

### 1.2 결정 표

| ID | 결정 | 근거 |
|---|---|---|
| A1 | FE 는 **별도 레포**(`ziplog-FE`), 이 레포(`ziplog-BE`)에는 API 와 batch 만 둔다 | FE 는 빌드 도구(npm/Vite)·CI 가 완전히 달라 분리해도 잃는 게 없다. BE·batch 는 스키마를 공유한다 |
| A2 | BE·batch 는 **같은 레포의 Gradle 멀티모듈**로 두고, 레포는 분리하지 않는다 | 1인 프로젝트. 레포 분리는 마이그레이션 동기화·버전 관리 비용만 늘린다 |
| A3 | 운영은 **서버 1대 + `docker compose`**. 단 API·batch 는 **컨테이너를 분리**한다 | 규모(API 당 일일 10,000건, 서울 25개 구)에 비해 인프라 분리는 과하다. 컨테이너 분리만으로 장애·배포 격리가 된다 |
| A4 | `raw`·`core`·`mart` 에 쓰는 주체는 **batch 하나**. API 가 쓰는 곳은 **재수집 요청 테이블 하나**뿐이다 | 쓰기 주체를 하나로 두어 두 앱 사이의 로직 의존을 없앤다 |
| A5 | 수동 재수집은 **요청 테이블 + batch 폴링**으로 처리한다. API 가 셸·프로세스를 직접 실행하지 않는다 | §1.4 비교 참고. 프로세스 경계 유지, 상태 추적, 중복 방지, 재기동 후 처리 |
| A6 | 요청 상태는 `PENDING → RUNNING → DONE / FAILED`. 폴링은 **1분 주기**, 가져올 때 `SELECT … FOR UPDATE SKIP LOCKED` | 수집은 수 분 단위라 1분 지연은 무의미하다. batch 가 여러 대가 되어도 같은 요청을 중복으로 가져가지 않는다 |
| A7 | 모듈은 **`ziplog-db` / `ziplog-api` / `ziplog-batch`** 세 개. `common` 모듈은 **미리 만들지 않는다** | batch 는 SQL(MyBatis XML 매퍼)로 쓰고 API 는 JPA 로 읽어 공유할 엔티티가 거의 없다. 미리 만든 공통 모듈은 두 앱을 다시 묶는다. 실제 중복이 생기면 그때 추출한다 |
| A8 | JPA 엔티티는 **`ziplog-api` 에만** 둔다. api 의 엔티티는 읽기 전용이고, 집계·목록은 **JPA 네이티브 `@Query`** 로 쓴다 (SDD-004 D2·D3) | batch 는 대량 쓰기라 SQL 을 직접 쓴다. **MyBatis XML 매퍼**, raw 적재는 `<foreach>` 다중 VALUES (SDD-003 D16, 컨벤션 §11). api 는 중위값(`percentile_cont`) 집계라 JPQL 로 표현할 수 없다 |
| A9 | 마이그레이션 SQL 은 `ziplog-db` 에 두고 두 앱이 클래스패스로 포함한다. **`migrate` 실행은 batch 만** 한다. API 는 `spring.flyway.enabled=false` + JPA `ddl-auto: validate`. 단 api **테스트 설정에서만** migrate 를 켜서 빈 DB(CI)에서도 api 테스트가 단독으로 돈다 | 데이터의 주인이 batch 이고 Spring Batch 메타 테이블(SDD D11)도 batch 만 쓴다. 실행 주체가 하나여야 기동 순서가 명확하다 |
| A10 | batch 는 **상주 프로세스**. `@Scheduled` 두 개를 둔다: ① 정기 수집 — 요청 테이블에 시스템 요청 INSERT 만 한다 ② 폴링 — 1분마다 PENDING 요청을 꺼내 Job 을 실행한다 | 수동·정기 수집의 **실행 경로가 하나**로 합쳐져 이력·중복 방지가 같은 방식으로 된다. 배치 인스턴스가 1대인 동안 외부 cron·Quartz·ShedLock 은 쓰지 않는다 |
| A11 | batch 는 비즈니스 API 없이 **actuator(health, metrics)만** 연다. 외부 포트는 노출하지 않는다 | 상주 프로세스 생존 확인이 필요하다. compose `depends_on: condition: service_healthy` 로 "batch migrate 완료 → API 기동" 순서를 보장한다 |
| A12 | 패키지 루트를 모듈별로 나눈다: `com.ziplog.api.{region\|building\|budget\|meta\|stat\|common}` (SDD-004 D1), `com.ziplog.batch.{collect\|common}`. 로깅 AOP 는 **api 모듈에만** 둔다 | 모듈 간 컴포넌트 스캔이 섞이는 사고를 구조적으로 막는다. 기존 "collect 패키지는 AOP 제외" 규칙이 모듈 경계로 단순해진다 |
| A13 | `.env` 는 **루트 1개**. DB 접속 정보는 두 앱이 함께 쓰고, 공공데이터 인증키 6종(`DATA_GO_KR_*_SERVICE_KEY`)은 batch 만 읽는다. 두 앱의 `bootRun` 작업 디렉터리를 레포 루트로 고정해 상대 경로 `.env` 를 읽는다 | 로컬 설정을 한 곳에서 관리한다 |
| A14 | 로컬 `compose.yaml` 은 지금처럼 **DB 만** 띄운다. 앱은 `./gradlew :ziplog-batch:bootRun`, `./gradlew :ziplog-api:bootRun` 으로 실행한다. 앱 컨테이너 정의는 배포 TRD 에서 추가한다 | 로컬 개발은 IDE 실행·디버깅이 편한 쪽을 택한다 |
| A15 | CI 는 지금처럼 **`./gradlew build` 하나로 전체 모듈**을 빌드한다. 모듈별 경로 필터는 빌드가 느려질 때 도입한다 | 현재 규모에서 CI 를 모듈별로 나누면 관리 부담만 는다 |
| A16 | 멀티모듈 전환은 **배치 구현 전에**, `chore/multi-module` 브랜치에서 **구조 이동만 담은 PR** 로 한다 (`git mv` 로 이력 보존, 기능 변경 없음) | 구조 이동과 기능 구현이 한 PR 에 섞이면 diff 를 리뷰할 수 없다 |

### 1.3 실행 흐름

**기동 순서**

1. PostgreSQL 기동
2. `ziplog-batch` 기동 → Flyway `migrate` → health `UP`
3. `ziplog-api` 기동 (batch `service_healthy` 이후) → JPA `validate`

**재수집 (수동·정기 공통)**

```mermaid
sequenceDiagram
    participant FE as 관리자 (API 호출)
    participant API as ziplog-api
    participant DB as PostgreSQL
    participant B as ziplog-batch

    alt 수동 재수집
        FE->>API: POST /api/admin/collect-requests
        API->>DB: INSERT 요청 (PENDING)
    else 정기 수집
        B->>DB: @Scheduled — INSERT 시스템 요청 (PENDING)
    end
    loop 1분마다
        B->>DB: SELECT … WHERE status='PENDING' FOR UPDATE SKIP LOCKED
        B->>DB: UPDATE status='RUNNING'
        B->>B: Job 실행 (raw → core → mart)
        B->>DB: UPDATE status='DONE' / 'FAILED' + batch_job_execution_id
    end
    FE->>API: GET /api/admin/collect-requests/{id}
    API->>DB: SELECT 상태
```

- 수동 재수집 API 는 인증과 함께 **2차 개발**이다 (`docs/API.md` §6, PRD §10). 그 전까지는 one-shot 실행으로 대신한다.
- 운영자가 서버에서 직접 실행하는 one-shot 수집(예: `docker compose run …`)은 허용한다. 다만 **API 가 이를 호출하지는 않는다.**

### 1.4 검토한 대안

**모듈 구성**

| 대안 | 판단 |
|---|---|
| ① 단일 모듈·단일 앱 (현재 구조) | 기각. 배치 장시간 실행·실패·배포가 API 가용성에 직접 영향을 준다. `collect` 만 AOP 에서 빼는 식의 예외 규칙이 계속 는다 |
| **② 같은 레포, 멀티모듈, 실행 앱 2개** | **채택** |
| ③ API·batch 레포 분리 | 기각. 1인 프로젝트에서 마이그레이션 소유권·버전 동기화 비용만 생긴다 |

**API → batch 재수집 트리거**

| 기준 | **폴링 (요청 테이블)** — 채택 | API 가 셸 스크립트 실행 — 기각 |
|---|---|---|
| 프로세스 경계 | 두 앱은 DB 로만 연결되고 서로를 모른다 | API 컨테이너가 batch 를 띄워야 한다 (docker socket 마운트, 같은 호스트, 또는 batch jar 동봉) |
| 보안 | 테이블 INSERT 뿐이다 | 웹 요청이 OS 명령으로 이어진다. 명령어 주입 위험, docker socket 은 사실상 root 권한 |
| 상태 추적 | 요청 → 실행 → 결과가 테이블에 남아 API 에서 바로 조회된다 | 프로세스가 끝나면 결과가 사라져 출력을 따로 수집해야 한다 |
| 중복·동시 실행 | 상태 전이 + Spring Batch 의 같은 JobParameters 중복 실행 차단 | 버튼을 두 번 누르면 프로세스가 두 개 뜬다 |
| 장애 시 | batch 가 죽어도 요청은 PENDING 으로 남아 재기동 후 처리된다 | 요청이 그냥 사라진다 |
| 지연 | 폴링 주기(최대 약 1분) | 즉시 |

API 가 `JobLauncher` 로 Job 을 직접 실행하는 방식도 기각한다. 두 앱을 같은 프로세스에 묶어야 해서 A2·A3 의 격리가 깨진다.

### 1.5 다른 문서로 넘긴 항목

| 항목 | 넘긴 곳 |
|---|---|
| 재수집 요청 테이블의 스키마 위치·컬럼, `collect_job` 과의 관계 | SDD-003 (수집 파이프라인) |
| 정기 수집 대상 범위(최근 N개월)와 실행 시각 | SDD-003 (수집 파이프라인) |
| API·batch 앱 컨테이너 정의, 배포 절차 | SDD-005 (배포·운영) |

### 1.6 후속 반영 (A16 의 전환 PR 에서 함께 처리 — 반영 완료)

- `CLAUDE.md`: 명령어(`:모듈:bootRun`), 모듈 표, 패키지 규칙 갱신
- `docs/conventions/coding-style.md`: 패키지 루트(A12), 로깅 AOP 적용 범위 문구 갱신
- `docs/sdd/001-db-modeling.md` D11: "migrate 실행 주체는 batch" 문구 추가
- `README.md`: 실행 방법 갱신
- 마이그레이션 파일 내용은 바뀌지 않으므로 ERD 재생성은 필요 없다
