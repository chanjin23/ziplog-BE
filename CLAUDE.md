# CLAUDE.md

서울 아파트·빌라(연립다세대)·오피스텔 실거래가 분석 서비스 백엔드. 국토교통부 실거래가 Open API 6종(유형 3 × 매매·전월세)을 **원천(raw) → 정제(core)** 로 적재한다. 집계(`mart`) 스키마는 있지만 MVP 에는 테이블이 없다 (화면 API 가 core 를 직접 집계)

- 현재 단계: **DB 모델링 완료** (Flyway V1~V22, 주거 유형 통합 SDD-002), **Gradle 멀티모듈 전환 완료**, **수집(API → raw)·정제(raw → core) 구현** (SDD-003 1·2단계, `collectJob` = `collectStep → coreLoadStep`). 조회 API(SDD-004) **MVP 화면 API 4.1~4.12 + `/api/meta` 구현 완료** (PR ①~④). 남은 것: 36개월 백필, 응답 시간 측정·캐시 결정, 구간 값 확정, 배포(SDD-005)
- 스택: Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Batch), MyBatis (batch), PostgreSQL 17, Flyway
- 설계 문서: 요구사항 `docs/PRD.md` / 아키텍처 `docs/TRD.md` / API 명세 `docs/API.md` / DB `docs/sdd/001-db-modeling.md`(raw·법정동) + `docs/sdd/002-housing-type-expansion.md`(유형 통합 core) / 수집 `docs/sdd/003-collect-pipeline.md` / 조회 API `docs/sdd/004-query-api.md` / 배포 `docs/sdd/005-deploy.md` (각 SDD 의 결정 D1~, 열린 이슈 O1~) / 모듈 구조 `docs/sdd/006-multi-module.md` / ERD `docs/erd/README.md` / 흐름 그림 `docs/diagrams/README.md`(HTML 원본, 고친 뒤 `python scripts/export_diagrams.py`) / 실행 가이드 `README.md`

## 명령어

```bash
docker compose up -d                                              # PostgreSQL → localhost:5434 (ziplog/ziplog/ziplog)
./gradlew :ziplog-batch:bootRun                                   # 상주: migrate → 수집 요청 폴링(1분)·정기 수집(04:00). health :8081
./gradlew :ziplog-batch:bootRun --args='--collect.request=ALL:11680:2024-10:2024-10'  # 수동 수집 요청 등록 후 종료
./gradlew :ziplog-api:bootRun                                     # API 앱 실행, migrate 안 함 (Windows: .\gradlew.bat)
./gradlew build                                                   # 전체 모듈 빌드 + 테스트 (DB 기동 필요. batch·api 테스트는 ziplog_batch_test·ziplog_api_test DB 를 자동 생성해 쓴다)
docker exec -it ziplog-db psql -U ziplog -d ziplog                # DB 접속
docker compose -f deploy/compose.yaml --env-file .env up -d --build db batch  # 운영 서버 적재 전용. 외부 공개는 --profile public (SDD-005)
python scripts/gen_erd.py                                         # docs/erd 재생성 (DB 기동 + 마이그레이션 적용 상태)
```

- 5432·5433·15432 는 이 PC 의 다른 프로젝트가 사용 중이라 **5434** 를 쓴다
- 환경 변수는 루트 `.env` 하나 (`.env.sample` 복사). `spring.config.import` 로 두 앱이 읽고, `bootRun` 작업 디렉터리는 레포 루트로 고정돼 있다

## 모듈 (TRD §1)

| 모듈 | 역할 | 패키지 루트 |
|---|---|---|
| `ziplog-db` | Flyway 마이그레이션 SQL 만 (`src/main/resources/db/migration`). 실행 코드 없음 | — |
| `ziplog-api` | 실행 앱: Web MVC + JPA 조회 API. `flyway.enabled=false` (테스트 설정에서만 migrate) | `com.ziplog.api` |
| `ziplog-batch` | 실행 앱: Spring Batch + MyBatis 수집·정제·집계. **Flyway migrate 실행 주체** | `com.ziplog.batch` |

- `common` 모듈은 만들지 않는다 (A7). JPA 엔티티는 api 에만 (A8). 두 앱은 DB 로만 연결된다

## 데이터 구조

| 계층 | 테이블 | 비고 |
|---|---|---|
| `raw` | `collect_job` | 수집 단위 `(api_type, lawd_cd, deal_ymd)` 로그. 1 job = 1 스냅샷, append-only |
| `raw` | `molit_{apt\|rh\|offi}_{trade\|rent}_raw` 6개 | API 필드 1:1, 전부 VARCHAR, 받은 값 그대로. `rh` = 연립다세대, `offi` = 오피스텔 |
| `core` | `legal_dong`, `region` | 전국 법정동 마스터(CSV seed) / 수집 대상 서울 25개 구 |
| `core` | `building`, `trade`, `rent` | 아파트·빌라·오피스텔 통합 (`house_type` = `APT`/`VILLA`/`OFFICETEL`). 건물 자연키 `(house_type, sgg_cd, umd_nm, jibun, building_nm)`, 거래는 `(house_type, 구, 월)` 단위 delete→insert 교체 |
| `mart` | (없음) | MVP 는 core 직접 집계 + 캐시 (SDD-002 D9, API11). 크기·보증금 구간은 조회 시점에 판정 |

## DB 규칙

- **커밋된 마이그레이션 파일은 수정하지 않는다.** 변경은 새 버전 `V{n}__{설명}.sql` 로 추가. (커밋 전 로컬 파일만 수정 가능, 이 경우 DB 초기화 필요)
- **모든 테이블·컬럼에 한글 `COMMENT`** 를 마이그레이션 하단 `-- ===== 한글 주석 =====` 구역에 작성. raw 컬럼은 `[API필드명] 의미` 형식
- 원천 테이블명은 `raw.{출처기관}_{데이터}_raw` (예: 국토교통부 → `molit_`), 컬럼은 API 필드의 snake_case, 타입은 길이 없는 `VARCHAR`
- 식별자는 snake_case. 금액 `BIGINT`(만원), 면적 `NUMERIC(8,2)`, 날짜 `DATE`, 시각 `TIMESTAMPTZ`
- raw 테이블은 쓰기 위주 → 인덱스는 `UNIQUE (collect_job_id, item_no)` 하나만
- 법정동 연간 갱신은 새 버전 마이그레이션으로 upsert, 사라진 코드는 삭제하지 말고 `is_active=false`
- JPA 는 `ddl-auto: validate`. 스키마는 Flyway 만 변경한다. 마이그레이션 파일은 `ziplog-db`, `migrate` 실행은 batch 만 한다
- **스키마를 바꾸면 같은 작업에서** 해당 SDD(raw·법정동은 001, core 는 002)의 절과 결정 표를 갱신하고 `python scripts/gen_erd.py` 로 ERD 를 재생성한다

## 코드 규칙

상세 규칙과 예시는 [`docs/conventions/coding-style.md`](docs/conventions/coding-style.md). 핵심:

- 패키지는 모듈별 루트 아래 도메인별: api `com.ziplog.api.{region|building|budget|meta|stat|common}` (화면 리소스별, 공용 집계는 `stat`), batch `com.ziplog.batch.{collect|common}` → 내부 `controller/dto/entity/mapper/repository/service`. `mapper` 는 api 에선 MapStruct, batch 에선 MyBatis
- 생성자 주입(`@RequiredArgsConstructor` + `private final`), `@Setter` 금지. 서비스는 인터페이스 없이 클래스 하나
- 엔티티: `@Getter @Builder @NoArgsConstructor(access = PROTECTED)`, `@Table(schema = …)` 명시, `columnDefinition` 등 DDL 속성 금지, 연관관계 `LAZY`
- DTO 는 Lombok 클래스 (`{Domain}{Action}RequestDto`, `{Domain}ResponseDto`). 엔티티 → DTO 는 MapStruct `toResponse`
- 예외는 `GlobalException(ErrorCode)` 하나. 코드 형식 `{DOMAIN}-{3자리}`, 메시지는 한글
- 컨트롤러는 `/api/{복수형}`, `ResponseEntity<T>` 반환, 엔드포인트마다 한글 주석 한 줄
- 조회 `@Transactional(readOnly = true)`, 쓰기 `@Transactional`. api 의 JPQL·네이티브 SQL 은 텍스트 블록. 중위값 집계는 네이티브 `@Query` + 프로젝션, 필터는 항상 값이 채워진 파라미터로 (SDD-004 D2)
- 화면·설정 API 의 코드값은 소문자 코드(`villa`), 한글 라벨은 `/api/meta` 에서만 (API8). enum 은 `common/code`
- batch SQL 은 MyBatis: `@Mapper` 인터페이스(`collect.mapper`) + XML(`resources/mapper/{도메인}/{Domain}Mapper.xml`). 서비스가 매퍼를 직접 호출, 값은 `#{}`, `${}` 는 enum 이 정한 테이블·컬럼명만, PG 배열·`YearMonth` 는 typeHandler 명시
- 수집은 Spring Batch + `RestClient` + MyBatis (raw 적재는 `<foreach>` 다중 VALUES 한 문장). 로깅 AOP 는 api 모듈의 controller·service 만 (batch 제외), 로그는 `{}` 플레이스홀더
- 테스트: JUnit5 + Mockito + AssertJ, `@DisplayName("기능 : 성공")`, `// given // when // then`. SQL·배치는 실제 PostgreSQL 통합 테스트

## 공공데이터 API 주의점

- 6종 경로 (`https://apis.data.go.kr/1613000/…`): 아파트 `RTMSDataSvcAptTrade/getRTMSDataSvcAptTrade`, `RTMSDataSvcAptRent/getRTMSDataSvcAptRent` / 연립다세대 **`RTMSDataSvcRHTrade2/getRTMSDataSvcRHTrade2`**(끝 `2`, 없으면 403), `RTMSDataSvcRHRent/getRTMSDataSvcRHRent` / 오피스텔 `RTMSDataSvcOffiTrade/getRTMSDataSvcOffiTrade`, `RTMSDataSvcOffiRent/getRTMSDataSvcOffiRent`. 키는 종류별 `.env` `DATA_GO_KR_*_SERVICE_KEY`
- 파라미터 `serviceKey, LAWD_CD(구 5자리), DEAL_YMD(YYYYMM), pageNo, numOfRows`. 응답 XML
- `.env` 키는 **Encoding 키**. 쿼리스트링에 **다시 인코딩하지 말고** 그대로 붙인다 (재인코딩 시 `SERVICE_KEY_IS_NOT_REGISTERED_ERROR`)
- `numOfRows=1000` + `totalCount` 기준 페이지 반복. `item_no = (pageNo-1)*numOfRows + 페이지 내 순번`
- 빈 값은 공백 한 칸 `" "`, 금액은 `"82,500"` (콤마 포함, 만원), 날짜는 `yy.MM.dd`, 계약기간은 `yy.MM~yy.MM` 또는 `~yy.MM`
- 6종 모두 법정동코드가 없다 → 법정동은 `(sggCd, umdNm)` 으로 `core.legal_dong` 매칭. 건물 일련번호(`aptSeq`)는 아파트 전월세에만 있다
- 건물명 필드: 아파트 `aptNm`, 연립다세대 `mhouseNm`, 오피스텔 `offiNm`. 전용면적은 소수 셋째 자리가 올 수 있다 (core 는 둘째 자리 반올림)
- 제공 시작월: 매매 2006-01, 전월세 2011-01. 일일 트래픽 API 당 10,000건

## Git

- `main` 에 직접 커밋하지 않는다. `feat/…`, `fix/…`, `docs/…`, `chore/…` 브랜치에서 작업 (이슈가 있으면 `feat/#12-설명`)
- 커밋 메시지: `type: 한글 요약` (`feat` / `fix` / `docs` / `chore` / `refactor` / `test`), 이슈가 있으면 `type: #12 한글 요약`. 본문에 변경 요점
- PR 본문은 `.github/PULL_REQUEST_TEMPLATE.md` 형식을 따른다. PR 마다 CI(`.github/workflows/pull-request.yml`)가 PostgreSQL 을 띄워 `./gradlew build` 를 돌린다
- PR 은 `gh pr create --base main` 으로 만들고 **merge commit** (`gh pr merge --merge`) 으로 머지
  - `gh` 가 없거나 인증이 안 돼 실패하면 설치를 강요하지 않는다. 브랜치를 푸시한 뒤 PR 제목·본문을 사용자에게 주고, 사용자가 GitHub 웹에서 직접 PR 생성·머지(merge commit)한다
- **커밋·푸시·PR 은 요청받았을 때만** 한다
- `.env` 는 절대 커밋하지 않는다

## 콜드스타트 (새 세션·`/clear` 직후)

1. `git status` 로 브랜치 확인. `main` 이면 작업 브랜치부터 만든다
2. 작업과 관련된 문서만 읽는다: DB → SDD, API → `docs/API.md`, 구조 → `docs/TRD.md`, 요구사항 → `docs/PRD.md`
3. DB 가 필요한 작업이면 `docker ps` 로 `ziplog-db` 기동 확인

## 검증 체크 (완료 보고 전)

- 직접 실행해서 확인한다. 최소 `./gradlew build` 통과, 스키마 변경 시 마이그레이션 적용 후 `psql` 로 결과 조회
- 보고에 실행한 명령과 결과를 적고, 확인하지 못한 것은 "미검증"으로 밝힌다
- 통과시키려고 테스트를 고치거나 건너뛰지 않는다

## 먼저 확인받을 작업

- 공공데이터 API **대량 호출** (대략 100회 이상, 예: 25개 구 × 여러 달)
- 로컬 DB 초기화 `docker compose down -v` (적재 데이터 전부 삭제)
- `.env` 수정
