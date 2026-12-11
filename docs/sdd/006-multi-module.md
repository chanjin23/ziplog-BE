# SDD-006. Gradle 멀티모듈 전환

| 항목 | 내용 |
|---|---|
| 상태 | 완료 (구현 후 사후 작성) |
| 작성일 | 2026-12-09 |
| 범위 | 단일 모듈을 `ziplog-db / ziplog-api / ziplog-batch` 로 나누는 구조 이동. 빌드 설정, 앱별 설정 파일, 테스트, 문서 반영 |
| 스택 | Gradle 9.9 (Groovy DSL), Spring Boot 4.2.0, Spring Batch 6.1, Flyway 12.11, PostgreSQL 17 |
| 상위 결정 | `docs/TRD.md` §1 (A1~A16). 이 문서는 TRD 가 정하지 않은 **구현 수준 결정**만 다룬다 |

> 이 SDD 는 구현(`chore/multi-module`)을 마친 뒤 작성했다. 결정은 구현 전 질의응답에서 합의한 내용이고, 검증 결과(§8)는 실제 실행 결과다.

---

## 1. 목표 / 비목표

### 목표
- TRD A2·A7 의 3모듈 구조로 옮긴다. **기능 변경은 없다** (A16)
- 마이그레이션 SQL 은 한 곳(`ziplog-db`)에 두고, `migrate` 실행 주체는 batch 하나로 한다 (A9)
- CI 의 빈 DB 에서도 모든 모듈의 테스트가 **실행 순서와 상관없이** 통과한다
- `git mv` 로 옮겨 마이그레이션 파일 이력과 Flyway checksum 을 그대로 유지한다

### 비목표 (이번 SDD 범위 밖)
- batch 의 actuator(A11), `@Scheduled` 정기 수집·폴링(A10), `RestClient` → 수집 파이프라인 SDD
- 재수집 요청 테이블 → 수집 파이프라인 SDD
- 앱 컨테이너 정의(Dockerfile, compose 서비스) → 배포·운영 SDD
- api 패키지 하위 도메인명 확정(API-O7) → 조회 API SDD

---

## 2. 전환 전 구조

```
ziplog-BE
├── build.gradle            # 단일 모듈. batch·jpa·flyway·webmvc 를 전부 포함
├── settings.gradle         # rootProject.name = 'ziplog'
└── src
    ├── main/java/com/ziplog/ZiplogApplication.java
    ├── main/resources/application.yaml          # flyway on, batch·jpa 설정 함께
    ├── main/resources/db/migration/V1~V13       # Flyway
    └── test/java/com/ziplog/ZiplogApplicationTests.java   # contextLoads (migrate 검증 겸용)
```

- Java 코드는 메인 클래스와 `contextLoads` 테스트 하나뿐이라 옮길 비즈니스 코드는 없다
- 마이그레이션만 적용하려면 `bootRun --args='--spring.main.web-application-type=none'` 을 썼다

---

## 3. 설계 결정

| ID | 결정 | 근거 |
|---|---|---|
| D1 | PR 범위는 **구조 이동 + 빌드 설정 + 문서**만. actuator·스케줄러·`RestClient` 는 넣지 않는다 | TRD A16. 기능이 섞이면 rename diff 를 리뷰할 수 없다 |
| D2 | 공통 빌드 설정은 루트 `build.gradle` 의 **`subprojects {}`** 에 둔다 (toolchain 21, repositories, group/version, JUnit Platform). Boot·dependency-management 플러그인은 루트에서 `apply false`, 실행 앱 두 모듈에서만 적용 | 모듈 3개 규모에서 `buildSrc` convention plugin 은 과하다. `ziplog-db` 에 Boot 플러그인을 적용하면 빈 bootJar 가 생긴다 |
| D3 | `group` 을 `com` → **`com.ziplog`** 로 바꾼다 | 초기 생성 시 잘못 들어간 값. 모듈 산출물 좌표가 `com.ziplog:ziplog-api` 가 된다 |
| D4 | 의존성은 **지금 쓰는 것만** 모듈별로 나눈다 (§5.2). batch 에는 JPA 를 넣지 않는다 | TRD A8. 미리 넣으면 batch 에 `EntityManagerFactory`·`ddl-auto` 가 따라온다 |
| D5 | `ziplog-db` 는 의존성 없는 `java-library`. 마이그레이션 위치는 **`ziplog-db/src/main/resources/db/migration`**, 클래스패스 경로 `classpath:db/migration` 은 그대로 | 파일 내용·이름이 같으면 Flyway checksum 도 같아서 기존 DB 와 호환된다 |
| D6 | api 운영 설정은 `flyway.enabled=false`. **api 테스트 설정에서만 migrate 를 켠다** (`testImplementation` 에 flyway 추가, `src/test/resources/application.yaml`) | CI 의 빈 DB 에서 api 테스트가 batch 테스트의 실행 순서에 의존하지 않게 한다. TRD A9 의 "API 도 마이그레이션을 클래스패스에 포함" 이 실제로 쓰이는 곳 |
| D7 | 패키지 루트는 `com.ziplog.api`, `com.ziplog.batch`. 메인 클래스는 `ZiplogApiApplication`, `ZiplogBatchApplication` | TRD A12. 기존 `ZiplogApplication`·테스트는 api 로 `git mv` 후 이름 변경, batch 는 새로 만든다 |
| D8 | batch 는 당분간 **`spring.main.web-application-type: none`** — 마이그레이션 적용 후 종료하는 앱 | 스케줄러가 없어 상주할 이유가 없다. 기존 `--args` 명령을 `./gradlew :ziplog-batch:bootRun` 하나로 대체. actuator 를 붙일 때 이 값을 바꾼다 (O2) |
| D9 | 두 앱의 **`bootRun` 작업 디렉터리를 레포 루트로 고정**한다. yaml 은 `optional:file:.env[.properties]` 그대로 | 모듈 bootRun 의 기본 작업 디렉터리는 모듈 폴더라 루트 `.env` 를 **에러 없이 못 읽는다** (optional). `file:../.env` 는 jar 실행 시 경로가 깨진다 (TRD A13) |
| D10 | 커밋은 3개: ① `git mv` 구조 이동만 ② Gradle·설정·메인 클래스 ③ 문서 | ①을 분리해야 rename 이력이 깨끗하게 남는다. ①단독으로는 패키지 선언이 맞지 않아 컴파일되지 않는다 (의도된 중간 상태) |

---

## 4. 목표 구조

```
ziplog-BE
├── build.gradle                 # 공통 설정 (subprojects), Boot 플러그인 apply false
├── settings.gradle              # include 'ziplog-db', 'ziplog-api', 'ziplog-batch'
├── ziplog-db
│   ├── build.gradle             # java-library, 의존성 없음
│   └── src/main/resources/db/migration/V1__ ~ V13__*.sql
├── ziplog-api
│   ├── build.gradle
│   └── src
│       ├── main/java/com/ziplog/api/ZiplogApiApplication.java
│       ├── main/resources/application.yaml      # flyway off, jpa validate
│       ├── test/java/com/ziplog/api/ZiplogApiApplicationTests.java
│       └── test/resources/application.yaml      # flyway on (테스트 전용)
└── ziplog-batch
    ├── build.gradle
    └── src
        ├── main/java/com/ziplog/batch/ZiplogBatchApplication.java
        ├── main/resources/application.yaml      # flyway on, web none
        └── test/java/com/ziplog/batch/ZiplogBatchApplicationTests.java
```

모듈 의존

```mermaid
flowchart LR
    API[ziplog-api] -->|implementation| DB[ziplog-db]
    BATCH[ziplog-batch] -->|implementation| DB
```

api ↔ batch 사이의 코드 의존은 없다 (TRD A7). 두 앱은 DB 로만 연결된다.

---

## 5. 빌드 명세

### 5.1 루트

| 파일 | 내용 |
|---|---|
| `settings.gradle` | `rootProject.name = 'ziplog'`, `include 'ziplog-db', 'ziplog-api', 'ziplog-batch'` |
| `build.gradle` | `org.springframework.boot 4.2.0`·`io.spring.dependency-management 1.1.7` 을 `apply false`. `subprojects { apply plugin: 'java'; group 'com.ziplog'; toolchain 21; mavenCentral; useJUnitPlatform }` |

### 5.2 모듈별 의존성

| 구분 | `ziplog-db` | `ziplog-api` | `ziplog-batch` |
|---|---|---|---|
| 플러그인 | `java-library` | Boot, dependency-management | Boot, dependency-management |
| 프로젝트 | — | `:ziplog-db` | `:ziplog-db` |
| implementation | — | `starter-webmvc`, `starter-data-jpa`, `starter-validation`, `mapstruct 1.6.3` | `starter-batch`, `starter-flyway`, `flyway-database-postgresql` |
| runtimeOnly | — | `postgresql` | `postgresql` |
| 애노테이션 처리 | — | lombok, mapstruct-processor, lombok-mapstruct-binding | lombok |
| test | — | `starter-webmvc-test`, `starter-data-jpa-test`, `starter-validation-test`, **`starter-flyway-test`, `flyway-database-postgresql`** (D6) | `starter-batch-test`, `starter-flyway-test` |
| `bootRun` | — | `workingDir = rootProject.projectDir` (D9) | `workingDir = rootProject.projectDir` (D9) |

- batch 의 DataSource 는 `starter-flyway` → `starter-jdbc` 로 들어온다. JPA 는 없다

---

## 6. 설정 파일 명세

| 키 | api (main) | api (test) | batch |
|---|---|---|---|
| `spring.application.name` | `ziplog-api` | `ziplog-api` | `ziplog-batch` |
| `spring.config.import` | `optional:file:.env[.properties]` | 동일 | 동일 |
| `spring.datasource.*` | `${DB_URL:…5434/ziplog}` 등 | 동일 | 동일 |
| `spring.flyway.enabled` | **false** | **true** | **true** |
| `spring.jpa.hibernate.ddl-auto` | validate | validate | — (JPA 없음) |
| `spring.jpa.open-in-view` | false | false | — |
| `spring.main.web-application-type` | (기본: servlet) | (기본) | **none** (D8) |
| `spring.batch.jdbc.initialize-schema` | — | — | never (단, O1 참고) |
| `spring.batch.job.enabled` | — | — | false |

---

## 7. 실행 방법 변화

| 목적 | 전환 전 | 전환 후 |
|---|---|---|
| 마이그레이션만 적용 | `./gradlew bootRun --args='--spring.main.web-application-type=none'` | `./gradlew :ziplog-batch:bootRun` |
| API 앱 실행 | `./gradlew bootRun` (migrate 함께) | `./gradlew :ziplog-api:bootRun` (migrate 안 함, batch 먼저) |
| 전체 빌드·테스트 | `./gradlew build` | 동일 (TRD A15) |

---

## 8. 수용 기준 (검증 결과)

- [x] `git status` 에서 V1~V13 이 모두 rename(`R`) 으로 잡히고, 파일 내용 변경이 없다
- [x] `./gradlew clean build` 통과 — `ziplog-api`·`ziplog-batch` 의 `contextLoads` 2건 성공 (로컬 DB, 2026-12-09)
- [x] **빈 DB** 에서 `:ziplog-api:test` 만 단독 실행 시 마이그레이션 13개가 적용되고 통과한다 (임시 DB `ziplog_mm_check`, 확인 후 삭제)
- [x] **빈 DB** 에서 `:ziplog-batch:bootRun` 이 마이그레이션 13개를 적용하고 정상 종료한다
- [x] `.env` 를 필수 import(`--spring.config.import=file:.env[.properties]`)로 강제해도 두 앱의 `bootRun` 이 기동한다 → 루트 `.env` 를 읽는다
- [x] 기존 DB(V13 적용 상태)에서 `:ziplog-api:bootRun` 이 Flyway 없이 8080 으로 기동한다
- [ ] PR CI(`pull-request.yml`, 빈 PostgreSQL)에서 `./gradlew clean build` 통과 — PR 생성 후 확인

---

## 9. 문서 반영 (TRD §1.6)

| 문서 | 반영 내용 |
|---|---|
| `CLAUDE.md` | 명령어(`:모듈:bootRun`), 모듈 표, 패키지 규칙, 로깅 AOP 범위, `.env` 위치 |
| `docs/conventions/coding-style.md` | §1 패키지 트리를 모듈별 루트로, §13 AOP 는 api 모듈만 + pointcut `com.ziplog.api..` |
| `docs/sdd/001-db-modeling.md` | D11 에 "migrate 실행 주체는 batch", §8 마이그레이션 위치·설정 예시 |
| `docs/TRD.md` | A9 에 api 테스트 migrate(D6), A13 에 bootRun 작업 디렉터리(D9), §1.6 반영 완료 표시 |
| `README.md` | 실행 방법, DB 초기화 명령, 프로젝트 구조, 문제 해결 |
| `.github/workflows/pull-request.yml` | 검증 주석을 "batch·api 각 모듈의 contextLoads" 로 |
| `docs/sdd/README.md` | 이 SDD 추가 |

ERD 는 마이그레이션 내용이 바뀌지 않아 재생성하지 않는다.

---

## 10. 열린 이슈

| ID | 이슈 | 현재 | 해소 시점 |
|---|---|---|---|
| O1 | Spring Boot 4 의 `spring-boot-starter-batch` 에는 **JDBC JobRepository 자동 구성(`spring-boot-batch-jdbc`)이 없다.** 그래서 `spring.batch.jdbc.initialize-schema` 가 적용되지 않고, V2 로 만든 메타 테이블도 쓰이지 않는다 | 전환 전 단일 모듈부터 같은 상태. 기능 변경 금지(D1)라 그대로 옮겼다. SDD-001 §10 의 미체크 수용 기준(메타 테이블 + Job 실행)과 같은 문제 | **해소** (SDD-003 D14, 2026-12-11): `spring-boot-starter-batch-jdbc` 로 교체, `collectJob` 실행이 `batch_job_execution` 에 기록됨 |
| O2 | batch 를 상주 프로세스로 바꿀 때 `web-application-type: none` 을 풀고 actuator 포트를 연다 (TRD A11) | `none` (D8) | **해소** (SDD-003 D14): 상주 프로세스, `server.port: 8081` 에 actuator health |
| O3 | api 는 `:ziplog-db` 를 `implementation` 으로 받지만 운영 클래스패스엔 Flyway 가 없어 SQL 이 쓰이지 않는다. `testImplementation` 으로 좁힐 수 있다 | TRD A9 문구("두 앱이 클래스패스로 포함")대로 `implementation` 유지. 실제 사용처는 테스트뿐 | 배포 SDD 에서 api 이미지 크기·구성 정할 때 재검토 |
| O4 | api 패키지 하위 도메인명 (`complex` → `building` 등, API-O7) | 컨벤션 기존 이름(`region/complex/trade/rent`) 유지 | 조회 API SDD |
