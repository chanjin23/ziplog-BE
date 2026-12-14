# 코딩 컨벤션

> 기준: [CampingOn-BE](https://github.com/chanjin23/CampingOn-BE) 에서 직접 작성한 코드(공공데이터 수집 `public_data`, 캠프 엔티티·리포지토리, 로깅 AOP)와 팀 공통 규칙.
> ziplog 환경(PostgreSQL + Flyway, Spring Batch, Spring Boot 4.2)에 맞지 않는 부분은 바꿔서 적용했다. 바꾼 부분은 **[변경]** 으로 표시.

## 1. 패키지 구조

**[변경]** 패키지 루트를 모듈별로 나눈다 (TRD A12). 모듈 안에서는 도메인별로 나누고, 각 도메인 아래는 계층별로 나눈다. 같은 모듈의 여러 도메인이 함께 쓰는 것은 그 모듈의 `common` 에 둔다. 모듈을 가로지르는 공통 모듈은 만들지 않는다 (TRD A7).

```
com.ziplog.api                 # ziplog-api 모듈. 화면 리소스별 (SDD-004 D1)
├── region       # /api/regions/** — legal_dong, region
├── building     # /api/buildings/** — core.building
├── budget       # /api/budget-recommendations
├── meta         # /api/meta — 설정값·기준일
├── stat         # 공용 집계: 필터 해석, 기간, Stat·DealCards·JeonseRatio (core.trade, core.rent)
└── common
    ├── aop
    ├── code         # 코드값 enum (HouseType, DealType …, §5)
    ├── config       # SettingProperties 등
    ├── converter
    ├── dto          # PageResponse, 공통 필터 요청 DTO
    ├── exception
    └── util

com.ziplog.batch               # ziplog-batch 모듈
├── collect      # 수집 배치: molit API 호출, raw 적재, core 반영
│   ├── client       # MolitApiType, MolitApiClient, MolitXmlParser
│   ├── command      # 실행 인자 수동 요청 등록 (--collect.request)
│   ├── dto
│   ├── job          # Spring Batch Job·Step·Tasklet·Listener
│   ├── mapper       # MyBatis @Mapper (CollectMapper) + 도메인 전용 TypeHandler
│   ├── scheduler    # @Scheduled 폴링·정기 수집, 기동 정리
│   └── service
└── common
    ├── config
    ├── exception
    └── mybatis      # 공통 TypeHandler (YearMonth, VARCHAR[])

ziplog-batch/src/main/resources/mapper   # MyBatis XML. 도메인 폴더 / {Domain}Mapper.xml
└── collect/CollectMapper.xml
```

도메인 내부: `controller / dto / entity / mapper / repository / service` (필요한 것만 만든다). batch 는 위처럼 `client / command / job / scheduler` 를 더 쓴다. 검증 헬퍼는 `utils/XxxValidate`.

**[변경]** `mapper` 는 모듈마다 뜻이 다르다: api 는 MapStruct(엔티티 → DTO, §7), batch 는 MyBatis 매퍼(SQL, §11). batch 에는 JPA·`repository` 가 없다 (TRD A8).

## 2. 이름 규칙

| 대상 | 규칙 | 예 |
|---|---|---|
| 컨트롤러 | `{Domain}Controller` | `TradeController` |
| 서비스 | `{Domain}Service` (인터페이스 없이 클래스 하나) | `TradeService` |
| 리포지토리 (api, JPA) | `{Entity}Repository` | `AptTradeRepository` |
| 검증 헬퍼 | `{Domain}Validate` | `TradeValidate` |
| 요청 DTO | `{Domain}{Action}RequestDto` | `TradeSearchRequestDto` |
| 응답 DTO | `{Domain}ResponseDto`, 목록은 `{Domain}ListResponseDto` | `TradeMonthlyResponseDto` |
| 외부 API 원본 DTO | `{Source}{Data}Dto` + 중첩 `Item` | `MolitAptTradeDto.Item` |
| 매퍼 | `{Domain}Mapper`. api 는 MapStruct, batch 는 MyBatis `@Mapper` + 같은 이름의 XML | `TradeMapper`, `CollectMapper` |
| MyBatis TypeHandler | `{Java 타입}TypeHandler` | `YearMonthTypeHandler`, `StringListTypeHandler` |
| 상수 클래스 | `{Source}ApiConstants` | `MolitApiConstants` |
| API 경로 enum | `{Source}ApiPath` | `MolitApiPath` |
| 메서드 | 조회 `get…`/`find…`, 생성 `create…`, 수정 `update…`, 외부 호출 `fetch…`, 적재 `upsert…`/`load…` | `fetchTradeData()` |

## 3. 의존성 주입과 Lombok

- 생성자 주입만 사용: `@RequiredArgsConstructor` + `private final` 필드. `@Autowired` 필드 주입 금지
- 로그는 `@Slf4j`
- `@Setter` 금지 (엔티티·DTO 모두)
- 설정값은 `@Value("${…}")` 또는 `@ConfigurationProperties`

```java
@Service
@RequiredArgsConstructor
@Slf4j
public class TradeService {

    private final AptTradeRepository aptTradeRepository;
    private final TradeMapper tradeMapper;
}
```

## 4. 엔티티

```java
@Entity
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PROTECTED)
@Table(schema = "core", name = "building")
public class Building {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long buildingId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bjd_cd")
    private LegalDong legalDong;

    private String buildingNm;   // 건물명

    // 아파트 전월세 적재 시 단지 일련번호 보강
    public void fillAptSeq(String aptSeq) {
        if (this.aptSeq == null) {
            this.aptSeq = aptSeq;
        }
    }
}
```

- `@Getter @Builder @NoArgsConstructor(access = PROTECTED)`. 값 변경은 의미 있는 이름의 메서드(`cancel()`, `fillAptSeq()`)로
- 스키마는 반드시 `@Table(schema = "raw|core|mart", name = …)` 로 명시
- **[변경]** `columnDefinition`, `length`, `nullable` 등 DDL 속성은 쓰지 않는다. 스키마는 Flyway 가 정하고 JPA 는 `ddl-auto: validate` 로 일치 여부만 확인한다
- **[변경]** 생성·수정 시각은 DB 기본값(`now()`)으로 채운다. `BaseEntity` / JPA Auditing 은 쓰지 않는다
- 연관관계는 모두 `FetchType.LAZY`. 컬렉션은 `@Builder.Default` 로 초기화
- 배치가 SQL 로만 채우는 테이블(raw, mart)은 엔티티를 만들지 않거나 조회 전용으로 둔다

## 5. enum 과 Converter

**[변경]** DB 에는 대문자 영문 코드, **API 요청·응답에는 소문자 코드**를 쓴다. 한글 라벨은 응답에 넣지 않고 `/api/meta` 에서만 준다 (API8, SDD-004 D6). 코드가 URL 쿼리에 그대로 들어가 요청 값과 응답 값이 같아야 하기 때문이다. 배치 실행 API(2차)는 DB 코드 그대로 쓴다 (API16).

```java
@Getter
@AllArgsConstructor
public enum HouseType {
    APT("apt", "아파트"),
    VILLA("villa", "빌라"),
    OFFICETEL("officetel", "오피스텔");

    @JsonValue
    private final String code;     // API 코드 (URL 쿼리·응답)
    private final String label;    // 한글 라벨 (/api/meta 로만 노출)

    public static HouseType fromCode(String code) {
        return Arrays.stream(values())
                .filter(type -> type.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
```

- 코드값 enum 은 `common/code` 에 둔다. 설정으로 바뀌는 구간(크기·보증금)의 라벨·경계는 enum 에 두지 않고 설정값에서 읽는다

- DB 값과 enum 이름이 같으면 `@Enumerated(EnumType.STRING)`
- 다르면 `common/converter` 에 `AttributeConverter(autoApply = true)` 를 만들고, 알 수 없는 값은 `GlobalException` 으로 던진다

## 6. DTO

- Lombok 클래스: `@Getter @Builder @NoArgsConstructor @AllArgsConstructor` (+ 필요 시 `@ToString`)
- 날짜 응답 형식은 `@JsonFormat(shape = STRING, pattern = "yyyy-MM-dd")` 로 명시
- 외부 API 응답 DTO 는 응답 구조대로 중첩 클래스(`Response` → `Body` → `Items` → `Item`)로 만들고, 필드 옆에 한글 설명 주석

```java
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeMonthlyResponseDto {

    private String dealYm;          // 계약년월 YYYYMM
    private String sggNm;           // 시군구명
    private Integer tradeCount;     // 거래 건수
    private Long medianAmount;      // 중위 거래금액 (만원)
}
```

## 7. MapStruct

엔티티 → 응답 DTO 변환에 사용한다. raw → core 변환은 SQL 로 하므로 MapStruct 대상이 아니다.

```java
@Mapper(componentModel = "spring")
public interface TradeMapper {

    @Mapping(source = "legalDong.umdNm", target = "umdNm")
    TradeResponseDto toResponse(AptTrade aptTrade);

    List<TradeResponseDto> toResponseList(List<AptTrade> aptTrades);
}
```

- 메서드 이름: `toEntity`, `toResponse`, `toResponseList`, `to{대상Dto}`
- 복잡한 계산은 매퍼 `expression` 대신 엔티티/서비스 메서드로

## 8. 서비스와 트랜잭션

- 인터페이스 없이 클래스 하나. 구현이 둘 이상 필요해질 때만 인터페이스 분리
- 조회 메서드는 `@Transactional(readOnly = true)`, 쓰기 메서드는 `@Transactional` (메서드 단위로 붙인다)
- 존재 확인·상태 검증은 `{Domain}Validate` 에 모아 엔티티를 반환하거나 예외를 던진다

```java
@Component
@RequiredArgsConstructor
public class BuildingValidate {

    private final BuildingRepository buildingRepository;

    public Building validateBuildingById(Long buildingId) {
        return buildingRepository.findById(buildingId)
                .orElseThrow(() -> new GlobalException(ErrorCode.BUILDING_NOT_FOUND_BY_ID));
    }
}
```

## 9. 예외 처리

예외 클래스는 `GlobalException` 하나만 쓰고, 종류는 `ErrorCode` enum 으로 구분한다.

```java
@Getter
@AllArgsConstructor
public enum ErrorCode {

    BUILDING_NOT_FOUND_BY_ID(HttpStatus.NOT_FOUND, "BUILDING-001", "해당 건물을 찾을 수 없습니다."),

    MOLIT_API_BAD_REQUEST(HttpStatus.BAD_REQUEST, "MOLIT-001", "잘못된 실거래가 API 요청입니다."),
    MOLIT_API_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "MOLIT-002", "실거래가 API 서버 오류입니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
```

- 코드 형식은 **`{DOMAIN}-{3자리 번호}`** (예: `TRADE-001`). 도메인 안에서 번호는 중복 없이 순서대로
- 메시지는 한글 문장, 마침표로 끝낸다
- `@RestControllerAdvice` 의 `GlobalExceptionHandler` 가 `ErrorResponse` 로 변환한다
- 응답 형식: `{"success": false, "code": "TRADE-001", "message": "…"}`
- 외부 API 오류는 원인 예외를 로그로 남긴 뒤 `GlobalException` 으로 감싼다

## 10. 컨트롤러

```java
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/trades")
public class TradeController {

    private final TradeService tradeService;

    // 시군구별 월간 매매 통계 조회
    @GetMapping("/monthly")
    public ResponseEntity<List<TradeMonthlyResponseDto>> getMonthlyTrades(
            @RequestParam("sggCd") String sggCd,
            @RequestParam("dealYm") String dealYm) {

        return ResponseEntity.ok(tradeService.getMonthlyTrades(sggCd, dealYm));
    }
}
```

- 경로는 `/api/{복수형 리소스}`
- 반환은 항상 `ResponseEntity<T>`. 본문이 없으면 `ResponseEntity.ok().build()`
- `@PathVariable("…")`, `@RequestParam("…")` 은 이름을 명시
- 엔드포인트마다 한글 주석 한 줄. 컨트롤러에는 비즈니스 로직을 두지 않는다

## 11. 리포지토리와 쿼리

### 11.1 api (JPA)

- JPQL·네이티브 SQL 은 텍스트 블록 `"""` 으로 작성
- **[추가]** 중위값 집계는 네이티브 `@Query` + 인터페이스 프로젝션. 선택 필터에 `(:x IS NULL OR …)` 를 쓰지 않고, 서비스가 기본값을 채운 파라미터를 항상 넘긴다 (SDD-004 D2·§5.3)
- N+1 은 fetch join, `@EntityGraph`, `@BatchSize` 로 해결. 페이징 + fetch join 에는 `countQuery` 를 함께 작성
- 벌크 수정·삭제는 `@Modifying` + `WHERE … IN :ids`

### 11.2 batch (MyBatis)

**[변경]** batch 의 SQL 은 MyBatis XML 매퍼에 둔다 (SDD-003 D16). 자바 코드에 SQL 문자열을 두지 않는다.

- 인터페이스는 `{도메인}.mapper.{Domain}Mapper` + `@Mapper`, XML 은 `resources/mapper/{도메인}/{Domain}Mapper.xml` (namespace = 인터페이스 FQCN). 서비스가 매퍼를 직접 호출한다
- 파라미터는 전부 `@Param` 으로 이름을 붙인다
- 값은 `#{}` 로 바인딩한다. `${}` 는 **enum 상수처럼 코드가 정한 식별자(테이블·컬럼명)** 에만 쓴다. 사용자 입력은 절대 `${}` 에 넣지 않는다
- 결과는 record + `<resultMap><constructor>`. PostgreSQL 배열·`YearMonth` 는 `typeHandler` 를 **명시**한다 (전역 등록하지 않는다: `List` 전체에 걸리면 다른 매핑이 조용히 바뀐다)
- `INSERT/UPDATE … RETURNING` 은 `<select flushCache="true">` 로 쓴다. 세션 캐시에 걸려 같은 트랜잭션에서 실행이 건너뛰어지지 않게 한다
- `<`, `>`, `&&` 가 들어가면 `<![CDATA[ … ]]>` 로 감싼다
- 대량 INSERT 는 `<foreach>` **다중 VALUES 한 문장** (페이지 1,000행). 행 수 × 컬럼 수가 PostgreSQL 바인드 파라미터 한도(65,535) 안인지 확인한다. 빈 목록이면 호출하지 않는다
- 트랜잭션 경계는 서비스(`@Transactional`, `TransactionTemplate`)가 정한다. Spring Batch 메타 테이블은 Spring Batch 가 직접 다룬다

```xml
<insert id="insertRawItems">
    INSERT INTO ${type.rawTable} (
           collect_job_id
         , item_no
         <foreach collection="type.columns" item="column">
         , ${column}
         </foreach>
    ) VALUES
    <foreach collection="rows" item="row" index="index" separator=",">
    (
           #{collectJobId}
         , #{startItemNo} + #{index}
         <foreach collection="row" item="value">
         , #{value, jdbcType=VARCHAR}
         </foreach>
    )
    </foreach>
</insert>
```

## 12. 공공데이터 수집 (collect)

CampingOn 의 `public_data` 수집 구조를 Spring Batch 로 옮긴다.

| 요소 | 규칙 |
|---|---|
| 상수 | `MolitApiConstants` (엔드포인트, `NUM_OF_ROWS = 1000`) |
| 경로 | `MolitApiPath` enum (`APT_TRADE("/RTMSDataSvcAptTrade/getRTMSDataSvcAptTrade")` …) |
| URI 생성 | `UriComponentsBuilder` 로 만들고 `build(true)` 로 **serviceKey 재인코딩 방지** |
| 페이지 반복 | `totalCount` 기준, `item_no = (pageNo-1) * NUM_OF_ROWS + 페이지 내 순번` |
| 건수 로그 | 단위(구·월)마다 `총 {}건 중 {}건 적재` 를 info 로 |

**[변경]** 사항

| CampingOn | ziplog |
|---|---|
| `@Scheduled` + `while` 반복 | Spring Batch Job / Step (스케줄은 Job 실행만 담당) |
| `RestTemplate` | `RestClient` (Boot 4 권장) |
| `Connection` 을 직접 열고 `addBatch` | MyBatis `<foreach>` 다중 VALUES INSERT (트랜잭션은 Spring 이 관리) |
| SQL 상수를 문자열 `+` 로 연결 | MyBatis XML 매퍼 (`CollectMapper.xml`, §11.2) |

- raw 적재 → core 반영의 SQL 규칙은 [SDD-002](../sdd/002-housing-type-expansion.md) §6 (단위 `(house_type, 구, 월)` 교체), 수집 흐름은 [SDD-003](../sdd/003-collect-pipeline.md) 을 따른다
- API 대량 호출 전에는 일일 트래픽(API 당 10,000건)을 계산한다

## 13. 로깅

- 메시지는 플레이스홀더 `{}` 사용. 문자열 `+` 연결 금지
- 레벨: 정상 흐름 요약 `info`, 상세 추적 `debug`, 복구 가능한 이상 `warn`, 실패 `error` (예외 객체를 마지막 인자로)
- **[변경]** 전역 로깅 AOP 는 **`ziplog-api` 모듈에만** 두고 `controller`, `service` 패키지에만 적용한다. batch 는 수만 건을 처리하므로 AOP 없이 Step 단위 건수만 남긴다 (TRD A12)

```java
@Pointcut("execution(* com.ziplog.api..controller..*(..)) || execution(* com.ziplog.api..service..*(..))")
private void applicationLayer() {
}
```

## 14. 테스트

단위 테스트는 JUnit5 + Mockito + AssertJ.

```java
@ExtendWith(MockitoExtension.class)
class TradeServiceTest {

    @InjectMocks
    private TradeService tradeService;

    @Mock
    private AptTradeRepository aptTradeRepository;

    @Test
    @DisplayName("시군구 월간 매매 통계 조회 : 성공")
    void getMonthlyTrades_success() {
        // given

        // when

        // then
    }
}
```

- 테스트 클래스: `{대상}Test`, 메서드: `{메서드}_{success|fail}_{조건}`
- `@DisplayName("{기능} : 성공|실패")` 한글로
- `// given // when // then` 구역을 나눈다
- **SQL 변환·배치는 실제 PostgreSQL 로 통합 테스트**한다 (raw → core 건수와 값 검증). Testcontainers 는 쓰지 않는다: batch 테스트는 `IntegrationTestSupport` 를 상속하고, 로컬 적재 데이터와 섞이지 않게 테스트 전용 DB `ziplog_batch_test` 를 자동으로 만들어 쓴다 (`TEST_DB_URL` 로 바꿀 수 있음). api 통합 테스트도 같은 방식으로 `ziplog_api_test` 를 쓰고, 데이터는 `@Sql` 픽스처로 넣고 지운다
- MyBatis 매퍼는 따로 mock 하지 않고 통합 테스트로 SQL 까지 검증한다. 테스트의 검증용 조회는 `JdbcTemplate` 을 써도 된다
- 외부 API 는 실제로 부르지 않는다: 클라이언트는 `MockRestServiceServer`, Job 은 `@MockitoBean` 클라이언트 + `src/test/resources/molit` 응답 픽스처

## 15. 주석과 포맷

- 주석은 한글. 클래스 역할은 Javadoc `/** */`, 메서드·코드 블록은 `//`, 필드는 옆에 짧은 설명
- 들여쓰기 4칸, 연속 줄은 8칸. 줄 길이 120자 이내
- **[추가]** 목록이 여러 줄이면 **한 줄에 하나씩, 콤마를 앞에** 둔다 (leading comma). 콤마 뒤 항목이 첫 항목과 같은 열에 오도록 맞춘다. 한 줄에 들어가는 짧은 목록은 그대로 둔다
  - MyBatis 매퍼 인터페이스: 파라미터가 2개 이상이면 적용 (`CollectMapper`)
  - SQL: SELECT 컬럼, INSERT 컬럼·VALUES, UPDATE SET 이 2개 이상이면 적용
- **[추가]** SQL 은 **키워드를 오른쪽 정렬**해 본문이 같은 열(`SELECT `·`UPDATE ` 다음, 7번째 칸)에서 시작하게 쓴다
  - `FROM`·`WHERE`·`SET`·`AND`·`OR` 은 앞을 띄워 끝을 맞추고, `GROUP BY`·`ORDER BY` 는 한 칸, `LIMIT` 은 한 칸 띄운다
  - 콤마는 본문 열 두 칸 앞 (`     , 항목`). INSERT 의 컬럼·VALUES 목록도 같은 열에 맞추고 괄호는 `INSERT …(` / `) VALUES (` / `)` 로 닫는다
  - 서브쿼리는 여는 괄호 다음 줄에서 본문 열에 맞춰 같은 규칙으로 쓴다. `RETURNING` 처럼 6자보다 긴 키워드는 문장 첫 열에 둔다
  - 한 줄짜리 함수 호출(`SELECT pg_advisory_xact_lock(…)`)은 그대로 둔다

```java
long insertRequest(@Param("source") String source
                 , @Param("types") List<MolitApiType> types
                 , @Param("unitCount") int unitCount);
```

```sql
SELECT collect_request_id
     , source
     , status
  FROM raw.collect_request
 WHERE status IN ('PENDING', 'RUNNING')
   AND collect_request_id = #{requestId}
 ORDER BY requested_at

UPDATE raw.collect_job
   SET status = #{status}
     , finished_at = now()
 WHERE collect_job_id = #{collectJobId}

INSERT INTO raw.collect_job (
       api_type
     , lawd_cd
) VALUES (
       #{unit.apiType}
     , #{unit.lawdCd}
)
RETURNING collect_job_id
```
- import 정리와 포맷은 IntelliJ 기본 설정을 따른다
- 사용하지 않는 import, 주석 처리된 코드, 디버깅용 `System.out` 은 커밋하지 않는다
- 해야 할 일은 `// TODO: 내용` 으로 남긴다
