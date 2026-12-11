# 코딩 컨벤션

> 기준: [CampingOn-BE](https://github.com/chanjin23/CampingOn-BE) 에서 직접 작성한 코드(공공데이터 수집 `public_data`, 캠프 엔티티·리포지토리, 로깅 AOP)와 팀 공통 규칙.
> ziplog 환경(PostgreSQL + Flyway, Spring Batch, Spring Boot 4.2)에 맞지 않는 부분은 바꿔서 적용했다. 바꾼 부분은 **[변경]** 으로 표시.

## 1. 패키지 구조

**[변경]** 패키지 루트를 모듈별로 나눈다 (TRD A12). 모듈 안에서는 도메인별로 나누고, 각 도메인 아래는 계층별로 나눈다. 같은 모듈의 여러 도메인이 함께 쓰는 것은 그 모듈의 `common` 에 둔다. 모듈을 가로지르는 공통 모듈은 만들지 않는다 (TRD A7).

```
com.ziplog.api                 # ziplog-api 모듈
├── region       # legal_dong, region
├── complex      # core.building (패키지명은 API-O7 에서 building 으로 확정 예정)
├── trade        # core.trade
├── rent         # core.rent
└── common
    ├── aop
    ├── config
    ├── converter
    ├── exception
    └── util

com.ziplog.batch               # ziplog-batch 모듈
├── collect      # 수집 배치: molit API 호출, raw 적재, core 반영
│   ├── client       # MolitApiType, MolitApiClient, MolitXmlParser
│   ├── command      # 실행 인자 수동 요청 등록 (--collect.request)
│   ├── dto
│   ├── job          # Spring Batch Job·Step·Tasklet·Listener
│   ├── repository   # JdbcTemplate + CollectSql
│   ├── scheduler    # @Scheduled 폴링·정기 수집, 기동 정리
│   └── service
└── common
    ├── config
    └── exception
```

도메인 내부: `controller / dto / entity / mapper / repository / service` (필요한 것만 만든다). batch 는 위처럼 `client / command / job / scheduler` 를 더 쓴다. 검증 헬퍼는 `utils/XxxValidate`.

## 2. 이름 규칙

| 대상 | 규칙 | 예 |
|---|---|---|
| 컨트롤러 | `{Domain}Controller` | `TradeController` |
| 서비스 | `{Domain}Service` (인터페이스 없이 클래스 하나) | `TradeService` |
| 리포지토리 | `{Entity}Repository`, JDBC 직접 사용 시 `{Domain}JdbcRepository` | `AptTradeRepository` |
| 검증 헬퍼 | `{Domain}Validate` | `TradeValidate` |
| 요청 DTO | `{Domain}{Action}RequestDto` | `TradeSearchRequestDto` |
| 응답 DTO | `{Domain}ResponseDto`, 목록은 `{Domain}ListResponseDto` | `TradeMonthlyResponseDto` |
| 외부 API 원본 DTO | `{Source}{Data}Dto` + 중첩 `Item` | `MolitAptTradeDto.Item` |
| 매퍼 | `{Domain}Mapper` | `TradeMapper` |
| 상수 클래스 | `{Source}ApiConstants`, SQL 은 `{Domain}Sql` | `MolitApiConstants`, `CollectSql` |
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

DB 에는 영문 코드, 응답에는 한글 라벨을 쓴다.

```java
@Getter
@AllArgsConstructor
public enum RentType {
    JEONSE("전세"),
    WOLSE("월세");

    @JsonValue
    private final String label;
}
```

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
public class ComplexValidate {

    private final AptComplexRepository aptComplexRepository;

    public AptComplex validateComplexById(Long complexId) {
        return aptComplexRepository.findById(complexId)
                .orElseThrow(() -> new GlobalException(ErrorCode.COMPLEX_NOT_FOUND_BY_ID));
    }
}
```

## 9. 예외 처리

예외 클래스는 `GlobalException` 하나만 쓰고, 종류는 `ErrorCode` enum 으로 구분한다.

```java
@Getter
@AllArgsConstructor
public enum ErrorCode {

    COMPLEX_NOT_FOUND_BY_ID(HttpStatus.NOT_FOUND, "COMPLEX-001", "해당 단지를 찾을 수 없습니다."),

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

- JPQL·네이티브 SQL 은 텍스트 블록 `"""` 으로 작성
- N+1 은 fetch join, `@EntityGraph`, `@BatchSize` 로 해결. 페이징 + fetch join 에는 `countQuery` 를 함께 작성
- 벌크 수정·삭제는 `@Modifying` + `WHERE … IN :ids`
- 집계·대량 처리 SQL 은 `{Domain}Sql` 상수 클래스에 모은다

```java
public final class CollectSql {

    private CollectSql() {
    }

    public static final String DELETE_TRADE_UNIT = """
            DELETE FROM core.trade
            WHERE house_type = ? AND sgg_cd = ? AND deal_date >= ? AND deal_date < ?
            """;
}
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
| `Connection` 을 직접 열고 `addBatch` | `JdbcTemplate.batchUpdate` / `JdbcBatchItemWriter` (트랜잭션은 Spring 이 관리) |
| SQL 상수를 문자열 `+` 로 연결 | 텍스트 블록 상수 (`CollectSql`) |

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
- **SQL 변환·배치는 실제 PostgreSQL 로 통합 테스트**한다 (raw → core 건수와 값 검증). Testcontainers 는 쓰지 않는다: batch 테스트는 `IntegrationTestSupport` 를 상속하고, 로컬 적재 데이터와 섞이지 않게 테스트 전용 DB `ziplog_batch_test` 를 자동으로 만들어 쓴다 (`TEST_DB_URL` 로 바꿀 수 있음)
- 외부 API 는 실제로 부르지 않는다: 클라이언트는 `MockRestServiceServer`, Job 은 `@MockitoBean` 클라이언트 + `src/test/resources/molit` 응답 픽스처

## 15. 주석과 포맷

- 주석은 한글. 클래스 역할은 Javadoc `/** */`, 메서드·코드 블록은 `//`, 필드는 옆에 짧은 설명
- 들여쓰기 4칸, 연속 줄은 8칸. 줄 길이 120자 이내
- import 정리와 포맷은 IntelliJ 기본 설정을 따른다
- 사용하지 않는 import, 주석 처리된 코드, 디버깅용 `System.out` 은 커밋하지 않는다
- 해야 할 일은 `// TODO: 내용` 으로 남긴다
