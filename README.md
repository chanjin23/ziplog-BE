# ziplog-BE

서울 아파트·빌라(연립다세대)·오피스텔 실거래가 분석 서비스 백엔드.
국토교통부 실거래가 Open API 6종(유형 3 × 매매·전월세)을 수집해 **원천(raw) → 정제(core)** 로 적재한다. 화면 API 는 core 를 직접 집계한다 (집계 `mart` 테이블은 MVP 에 없음).

> 현재 단계: **DB 모델링 완료** (Flyway V1~V22), Gradle 멀티모듈(`ziplog-db / api / batch`), **수집(API → raw)·정제(raw → core) 구현** (SDD-003 1·2단계). 조회 API 는 아직 구현 전이다.

## 기술 스택

- Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Batch, Validation), MyBatis 3.5 (batch SQL)
- PostgreSQL 17 (Docker), Flyway

## 사전 준비

| 항목 | 확인 |
|---|---|
| JDK 21 | `java -version` |
| Docker Desktop | `docker info` (실행 중이어야 함) |
| 공공데이터포털 인증키 | 아래 [환경 변수](#1-환경-변수-env) 참고 (수집 배치 구현 후 필요) |

## 실행 방법

### 1. 환경 변수 (`.env`)

`.env.sample` 을 복사해 `.env` 를 만들고 값을 채운다. **`.env` 는 `.gitignore` 에 포함되어 커밋되지 않는다.**

```bash
# macOS / Linux / Git Bash
cp .env.sample .env

# Windows PowerShell
Copy-Item .env.sample .env
```

`.env` 에서 채울 값

| 키 | 필수 | 값 |
|---|---|---|
| `DATA_GO_KR_APT_BRG_SERVICE_KEY` | 수집 시 | 아파트 매매 API 인증키 |
| `DATA_GO_KR_APT_RENT_SERVICE_KEY` | 수집 시 | 아파트 전월세 API 인증키 |
| `DATA_GO_KR_RH_TRADE_SERVICE_KEY` / `DATA_GO_KR_RH_RENT_SERVICE_KEY` | 수집 시 | 연립다세대 매매 / 전월세 API 인증키 |
| `DATA_GO_KR_OFFI_TRADE_SERVICE_KEY` / `DATA_GO_KR_OFFI_RENT_SERVICE_KEY` | 수집 시 | 오피스텔 매매 / 전월세 API 인증키 |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | 선택 | 비워두면 compose 기본값 (`localhost:5434`, `ziplog`/`ziplog`) |

인증키 주의사항
- 공공데이터포털 마이페이지의 **"일반 인증키(Encoding)"** 값을 그대로 붙여넣는다.
- Encoding 키(`%` 포함)는 **추가 URL 인코딩 없이** 쿼리스트링에 붙인다. 다시 인코딩하면 `SERVICE_KEY_IS_NOT_REGISTERED_ERROR` 가 난다.
- 활용신청 필요 API (각 일일 10,000건): 아파트 [매매](https://www.data.go.kr/data/15126469/openapi.do)·[전월세](https://www.data.go.kr/data/15126474/openapi.do), 연립다세대 [매매](https://www.data.go.kr/data/15126467/openapi.do)·[전월세](https://www.data.go.kr/data/15126473/openapi.do), 오피스텔 [매매](https://www.data.go.kr/data/15126464/openapi.do)·[전월세](https://www.data.go.kr/data/15126475/openapi.do) (주소는 `.env.sample` 과 같다)

### 2. DB 실행

```bash
docker compose up -d
```

- PostgreSQL 17 컨테이너 `ziplog-db` 가 **`localhost:5434`** 로 뜬다 (5432 는 다른 프로젝트와 충돌을 피하려고 사용 안 함)
- DB / 계정 / 비밀번호: `ziplog` / `ziplog` / `ziplog`

### 3. 애플리케이션 실행

실행 앱은 두 개다. **마이그레이션은 batch 만 적용**하므로 batch 를 먼저 실행한다.

```bash
# 1) batch: 상주 프로세스. Flyway migrate → 1분마다 수집 요청 폴링, 매일 04:00 정기 수집. health: localhost:8081/actuator/health
./gradlew :ziplog-batch:bootRun

# 2) api: 조회 API (localhost:8080). 마이그레이션은 하지 않고 JPA validate 만
./gradlew :ziplog-api:bootRun

# Windows PowerShell / CMD 는 ./gradlew 대신 .\gradlew.bat
```

batch 기동 로그에 아래가 보이면 성공 (이미 적용된 DB 면 `Schema "public" is up to date`):

```
Successfully applied 22 migrations to schema "public", now at version v22
```

### 수동 수집 요청 (백필·재수집)

상주 batch 가 떠 있는 상태에서 **다른 터미널**에서 요청만 등록한다. 등록 모드는 웹·스케줄러 없이 요청을 INSERT 하고 바로 종료하며, 실행은 상주 batch 가 1분 안에 가져간다 (SDD-003 §7).

```bash
# 형식 {종류 콤마|ALL}:{법정동코드 5자리 콤마|ALL}:{시작 yyyy-MM}:{끝 yyyy-MM}
./gradlew :ziplog-batch:bootRun --args='--collect.request=APT_TRADE,APT_RENT:11680:2024-01:2024-12 --collect.reason=재수집'
```

- 법정동코드 5자리: 10자리 법정동코드의 앞 5자리 = 시군구 단위 (API `LAWD_CD`, 예: `11680` 강남구). `core.region` 에 있는 코드만 받는다. `ALL` 은 `core.region` 에서 사용 중(enabled)인 구 전체
- 종류: `APT_TRADE, APT_RENT, RH_TRADE, RH_RENT, OFFI_TRADE, OFFI_RENT`. 한 요청은 단위(종류 × 구 × 월) 1,000개까지
- 진행 중 요청과 범위가 겹치면 거절된다. 결과는 `raw.collect_request`(요청), `raw.collect_job`(단위) 에서 본다
- 수집이 끝나면 같은 Job 의 `coreLoadStep` 이 core 에 반영한다 (`core.building / trade / rent`). 단위별 반영 건수는 `raw.collect_job.core_loaded_count`, 변환 불가로 버린 행 = `loaded_count - core_loaded_count` (SDD-003 §10)
- **API 당 일일 10,000건 한도**가 있다. 등록 로그의 "예상 호출 수" 를 확인한다

두 앱 모두 레포 루트의 `.env` 를 읽는다 (`bootRun` 작업 디렉터리가 루트로 고정돼 있다).

### 4. 확인

```bash
docker exec -it ziplog-db psql -U ziplog -d ziplog
```

```sql
-- 마이그레이션 이력 (V1~V21)
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;

-- 기준정보: 법정동 20,561행, 수집 대상 서울 25개 구
SELECT level, count(*) FROM core.legal_dong GROUP BY level;
SELECT r.sgg_cd, l.sgg_nm FROM core.region r JOIN core.legal_dong l USING (bjd_cd);

-- 테이블/컬럼 설명 (psql)
\dt+ raw.*
\d+ core.trade
```

IntelliJ Database 탭에서 `localhost:5434 / ziplog` 로 연결하면 컬럼 한글 설명이 함께 보인다.

### DB 초기화 (데이터까지 모두 삭제)

```bash
docker compose down -v   # 볼륨까지 삭제
docker compose up -d
./gradlew :ziplog-batch:bootRun   # V1~V21 다시 적용
```

## 배포

운영은 OCI 서버 1대에 `deploy/compose.yaml` (db·batch·api·nginx·certbot) 로 띄우고 nginx 가 80/443 을 직접 받는다 (`https://161-33-29-65.sslip.io`). 따라 하는 순서(서버 준비 → 적재·백필 → 외부 공개 → 프론트 연결 → 운영·문제 해결)는 [`docs/deploy-guide.md`](docs/deploy-guide.md), 설계 결정은 [`docs/sdd/005-deploy.md`](docs/sdd/005-deploy.md).

```bash
# 서버 레포 루트에서
docker compose -f deploy/compose.yaml --env-file .env up -d --build db batch                  # 적재 전용 (.env 에 DB_PASSWORD 필요)
docker compose -f deploy/compose.yaml --env-file .env --profile public up -d --build         # 외부 공개 포함 (DOMAIN·PUBLIC_BIND_IP 추가)
```

## 데이터 구조

| 계층 | 스키마 | 테이블 | 역할 |
|---|---|---|---|
| 원천 | `raw` | `collect_job` | 수집 단위(API, 구, 계약년월) 로그. 1 job = 1 스냅샷 |
| | | `molit_{apt,rh,offi}_{trade,rent}_raw` | 국토교통부 API 6종 응답을 필드 1:1, 문자열 그대로 보관 (`rh` 연립다세대, `offi` 오피스텔) |
| 정제 | `core` | `legal_dong`, `region` | 전국 법정동 마스터 / 수집 대상 시군구 |
| | | `building` | 건물 마스터 (아파트·빌라·오피스텔 통합, `house_type`) |
| | | `trade`, `rent` | 타입 변환·법정동코드 매칭된 매매 / 전월세 (유형 통합) |
| 집계 | `mart` | (없음) | MVP 는 화면 API 가 core 를 직접 집계 |

- 설계 문서: [SDD 목록](docs/sdd/README.md) — DB [001](docs/sdd/001-db-modeling.md)·[002](docs/sdd/002-housing-type-expansion.md), 수집 [003](docs/sdd/003-collect-pipeline.md)
- ERD: [docs/erd/README.md](docs/erd/README.md)
- 흐름 그림 (배치·API): [docs/diagrams/README.md](docs/diagrams/README.md)

## 프로젝트 구조

```
ziplog-BE
├── compose.yaml                         # 로컬 PostgreSQL
├── .env.sample                          # 환경 변수 템플릿 (복사해서 .env 생성)
├── .env                                 # 인증키 (직접 생성, 커밋 제외)
├── docs
│   ├── sdd/                             # 설계 문서 (SDD-001~)
│   └── erd/README.md                    # Mermaid ERD (scripts/gen_erd.py 로 생성)
├── scripts/gen_erd.py                   # DB 메타데이터 → docs/erd 재생성
├── scripts/export_diagrams.py           # docs/diagrams/*.html → svg/ 추출
├── ziplog-db                            # Flyway 마이그레이션 SQL 만 (실행 코드 없음)
│   └── src/main/resources/db/migration/V1__ ~ V21__*.sql
├── ziplog-api                           # 실행 앱: 조회 API (Web MVC + JPA), migrate 안 함
│   └── src/main/java/com/ziplog/api
└── ziplog-batch                         # 실행 앱: 수집·정제·집계 (Spring Batch + MyBatis), migrate 실행
    └── src/main/java/com/ziplog/batch
```

모듈 구성 근거는 [docs/TRD.md](docs/TRD.md) §1.

## 마이그레이션 규칙

- 적용된 마이그레이션 파일은 **수정하지 않는다.** 변경은 새 버전(`V22__...`)으로 추가
- JPA `ddl-auto: validate` — 엔티티와 스키마가 다르면 기동 실패
- 모든 테이블·컬럼에 한글 `COMMENT` 를 단다
- 법정동 연간 갱신: 새 CSV 수령 시 새 버전 마이그레이션으로 upsert, 사라진 코드는 `is_active=false` (삭제 금지)

## 문제 해결

| 증상 | 원인 / 해결 |
|---|---|
| `Connection refused ... 5434` | Docker Desktop 또는 `ziplog-db` 컨테이너가 꺼져 있음 → `docker compose up -d` |
| `Port 5434 is already allocated` | 다른 컨테이너가 사용 중 → `compose.yaml` 포트와 `DB_URL` 을 함께 변경 |
| `Validate failed: Migration checksum mismatch` | 이미 적용된 마이그레이션 파일이 수정됨 → 로컬이면 [DB 초기화](#db-초기화-데이터까지-모두-삭제), 아니면 수정 되돌리고 새 버전으로 추가 |
| `Port 8081 was already in use` (batch) | 상주 batch 가 이미 떠 있음. 수동 요청 등록은 `--collect.request` 로 실행하면 웹을 열지 않는다 |
| `Port 8080 was already in use` | 다른 앱이 8080 사용 중 → `./gradlew :ziplog-api:bootRun --args='--server.port=8081'` |
| api 기동 시 `Schema-validation: missing table` | 마이그레이션이 안 된 DB → `./gradlew :ziplog-batch:bootRun` 먼저 실행 |
