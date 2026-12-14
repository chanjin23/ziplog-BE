package com.ziplog.batch.collect.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ziplog.batch.collect.client.MolitApiClient;
import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.client.MolitPage;
import com.ziplog.batch.collect.client.MolitXmlParser;
import com.ziplog.batch.collect.dto.CollectRequest;
import com.ziplog.batch.collect.dto.CollectRequestCreateRequestDto;
import com.ziplog.batch.collect.scheduler.CollectStartupRecovery;
import com.ziplog.batch.collect.service.CollectRequestService;
import com.ziplog.batch.common.config.CollectProperties;
import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import com.ziplog.batch.support.MolitFixtures;
import com.ziplog.batch.support.IntegrationTestSupport;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * collectJob 통합 테스트: 실제 PostgreSQL(테스트 DB) + API 클라이언트 목 (SDD-003 D13)
 */
class CollectJobIntegrationTest extends IntegrationTestSupport {

    private static final String GANGNAM = "11680";
    private static final String SONGPA = "11710";

    @Autowired
    private CollectRequestService collectRequestService;
    @Autowired
    private JobOperator jobOperator;
    @Autowired
    private JobRepository jobRepository;
    @Autowired
    private Job collectJob;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private CollectProperties properties;

    @MockitoBean
    private MolitApiClient molitApiClient;

    @BeforeEach
    void cleanUp() {
        // IDENTITY 는 되돌리지 않는다: requestId 가 JobInstance 키라 테스트 간에 겹치면 안 된다
        jdbcTemplate.execute("""
                TRUNCATE core.trade, core.rent, core.building,
                         raw.molit_apt_trade_raw, raw.molit_apt_rent_raw, raw.molit_rh_trade_raw,
                         raw.molit_rh_rent_raw, raw.molit_offi_trade_raw, raw.molit_offi_rent_raw,
                         raw.collect_job, raw.collect_request
                """);
    }

    @Test
    @DisplayName("단위 2개 수집 (2페이지 + 0건) : 성공")
    void collectJob_success_paging() throws Exception {
        // given
        CollectRequest request = register(List.of("APT_TRADE"), List.of(GANGNAM), "2024-10", "2024-11");
        when(molitApiClient.fetchPage(MolitApiType.APT_TRADE, GANGNAM, "202410", 1))
                .thenReturn(page(1500, items(MolitApiType.APT_TRADE, 1000)));
        when(molitApiClient.fetchPage(MolitApiType.APT_TRADE, GANGNAM, "202410", 2))
                .thenReturn(page(1500, items(MolitApiType.APT_TRADE, 500)));
        when(molitApiClient.fetchPage(MolitApiType.APT_TRADE, GANGNAM, "202411", 1))
                .thenReturn(page(0, List.of()));

        // when
        JobExecution execution = run(request);

        // then
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(requestRow(request)).containsEntry("status", "DONE")
                .containsEntry("batch_job_execution_id", execution.getId());
        assertThat(jdbcTemplate.queryForList("""
                SELECT deal_ymd, status, total_count, page_count, loaded_count
                FROM raw.collect_job WHERE collect_request_id = ? ORDER BY deal_ymd
                """, request.collectRequestId()))
                .containsExactly(
                        Map.of("deal_ymd", "202410", "status", "SUCCESS", "total_count", 1500, "page_count", 2,
                                "loaded_count", 1500),
                        Map.of("deal_ymd", "202411", "status", "SUCCESS", "total_count", 0, "page_count", 1,
                                "loaded_count", 0));
        assertThat(jdbcTemplate.queryForMap(
                "SELECT count(*) AS cnt, min(item_no) AS min_no, max(item_no) AS max_no, "
                        + "count(DISTINCT item_no) AS distinct_no FROM raw.molit_apt_trade_raw"))
                .containsEntry("cnt", 1500L).containsEntry("min_no", 1).containsEntry("max_no", 1500)
                .containsEntry("distinct_no", 1500L);
        // Spring Batch 메타 테이블(V2)에 실행이 남는다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM batch_job_execution WHERE job_execution_id = ?", String.class, execution.getId()))
                .isEqualTo("COMPLETED");
    }

    @Test
    @DisplayName("6종 실제 응답 픽스처를 raw 컬럼에 원문 그대로 적재 : 성공")
    void collectJob_success_allTypesFixture() throws Exception {
        // given
        CollectRequest request = register(List.of("APT_TRADE", "APT_RENT", "RH_TRADE", "RH_RENT", "OFFI_TRADE",
                "OFFI_RENT"), List.of(GANGNAM), "2024-10", "2024-10");
        MolitXmlParser parser = new MolitXmlParser();
        for (MolitApiType type : MolitApiType.values()) {
            when(molitApiClient.fetchPage(type, GANGNAM, "202410", 1))
                    .thenReturn(parser.parse(MolitFixtures.load(type.name().toLowerCase())));
        }

        // when
        JobExecution execution = run(request);

        // then
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        for (MolitApiType type : MolitApiType.values()) {
            assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM " + type.getRawTable(), Long.class))
                    .as(type.name()).isEqualTo(2L);
        }
        assertThat(jdbcTemplate.queryForMap("""
                SELECT mhouse_nm, deal_amount, cdeal_type, house_type, land_ar
                FROM raw.molit_rh_trade_raw ORDER BY item_no LIMIT 1
                """))
                .containsEntry("mhouse_nm", "삼우파크").containsEntry("deal_amount", "36,000")
                .containsEntry("cdeal_type", " ").containsEntry("house_type", "다세대")
                .containsEntry("land_ar", "16.88");
        assertThat(jdbcTemplate.queryForMap(
                "SELECT use_rr_right, road_nm_sgg_cd FROM raw.molit_apt_rent_raw ORDER BY item_no LIMIT 1"))
                .containsEntry("use_rr_right", "사용").containsEntry("road_nm_sgg_cd", "11680");
    }

    @Test
    @DisplayName("한 단위가 오류 결과여도 다음 단위 수집 : 요청은 FAILED")
    void collectJob_fail_unitFailedThenContinue() throws Exception {
        // given
        CollectRequest request = register(List.of("RH_RENT"), List.of(GANGNAM, SONGPA), "2024-10", "2024-10");
        when(molitApiClient.fetchPage(MolitApiType.RH_RENT, GANGNAM, "202410", 1))
                .thenReturn(new MolitPage("99", "SERVICE ERROR", null, List.of()));
        when(molitApiClient.fetchPage(MolitApiType.RH_RENT, SONGPA, "202410", 1))
                .thenReturn(page(3, items(MolitApiType.RH_RENT, 3)));

        // when
        JobExecution execution = run(request);

        // then
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(jobStatuses(request)).containsExactly("11680 FAILED", "11710 SUCCESS");
        assertThat(requestRow(request)).containsEntry("status", "FAILED")
                .containsEntry("error_message", "실패 단위 1개, 성공 1/2");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT result_code FROM raw.collect_job WHERE lawd_cd = ?", String.class, GANGNAM)).isEqualTo("99");
    }

    @Test
    @DisplayName("일일 한도 초과면 남은 단위를 실행하지 않음 : 요청 FAILED")
    void collectJob_fail_quotaExceeded() throws Exception {
        // given
        CollectRequest request = register(List.of("OFFI_TRADE"), List.of(GANGNAM), "2024-09", "2024-11");
        when(molitApiClient.fetchPage(MolitApiType.OFFI_TRADE, GANGNAM, "202409", 1))
                .thenReturn(page(1, items(MolitApiType.OFFI_TRADE, 1)));
        when(molitApiClient.fetchPage(MolitApiType.OFFI_TRADE, GANGNAM, "202410", 1))
                .thenThrow(new GlobalException(ErrorCode.MOLIT_API_QUOTA_EXCEEDED, "HTTP 429"));

        // when
        JobExecution execution = run(request);

        // then
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(jdbcTemplate.queryForList(
                "SELECT deal_ymd || ' ' || status FROM raw.collect_job WHERE collect_request_id = ? ORDER BY 1",
                String.class, request.collectRequestId()))
                .containsExactly("202409 SUCCESS", "202410 FAILED");
        assertThat(requestRow(request)).containsEntry("status", "FAILED");
        assertThat((String) requestRow(request).get("error_message")).contains("MOLIT-003");
        verify(molitApiClient, never()).fetchPage(MolitApiType.OFFI_TRADE, GANGNAM, "202411", 1);
    }

    @Test
    @DisplayName("수동 요청 검증 (종류·기간·단위 한도·겹침) : 실패")
    void register_fail_validation() {
        // given
        String nextMonth = YearMonth.now(properties.zone()).plusMonths(1).toString();
        register(List.of("APT_TRADE"), List.of(GANGNAM), "2024-01", "2024-06");

        // when // then
        assertRegisterFails(List.of("HOUSE_TRADE"), List.of(GANGNAM), "2024-01", "2024-01", ErrorCode.INVALID_PARAMETER);
        assertRegisterFails(List.of("APT_TRADE"), List.of("99999"), "2024-01", "2024-01", ErrorCode.INVALID_PARAMETER);
        assertRegisterFails(List.of("APT_TRADE"), List.of(GANGNAM), "2024-03", "2024-01", ErrorCode.INVALID_PARAMETER);
        assertRegisterFails(List.of("APT_TRADE"), List.of(GANGNAM), "2024-01", nextMonth, ErrorCode.INVALID_PARAMETER);
        assertRegisterFails(List.of("APT_RENT"), List.of(GANGNAM), "2010-12", "2011-01", ErrorCode.INVALID_PARAMETER);
        // 6종 × 25개 구 × 12개월 = 1,800 > 1,000
        assertRegisterFails(List.of("APT_TRADE", "APT_RENT", "RH_TRADE", "RH_RENT", "OFFI_TRADE", "OFFI_RENT"),
                List.of(), "2023-01", "2023-12", ErrorCode.COLLECT_UNIT_LIMIT_EXCEEDED);
        assertRegisterFails(List.of("APT_TRADE", "RH_TRADE"), List.of(GANGNAM, SONGPA), "2024-06", "2024-08",
                ErrorCode.COLLECT_REQUEST_OVERLAPPED);
    }

    @Test
    @DisplayName("구 생략 시 수집 대상 구 전체로 펼침 : 성공")
    void register_success_allRegions() {
        // when
        CollectRequest request = register(List.of("RH_TRADE"), List.of(), "2024-01", "2024-02");

        // then
        assertThat(request.sggCds()).hasSize(25);
        assertThat(request.unitCount()).isEqualTo(50);
        assertThat(request.toUnits().getFirst().toString()).isEqualTo("RH_TRADE 11110 202401");
    }

    @Test
    @DisplayName("정기 요청: 매월 1일 12개월, 그 외 3개월, 겹치면 건너뜀 : 성공")
    void registerScheduled_success() {
        // given
        LocalDate firstDay = LocalDate.now(properties.zone()).withDayOfMonth(1);

        // when
        Optional<CollectRequest> monthly = collectRequestService.registerScheduled(firstDay);
        Optional<CollectRequest> daily = collectRequestService.registerScheduled(firstDay.plusDays(1));

        // then
        assertThat(monthly).isPresent();
        assertThat(monthly.get().unitCount()).isEqualTo(6 * 25 * 12);
        assertThat(monthly.get().source()).isEqualTo("SCHEDULED");
        assertThat(daily).isEmpty();

        // 진행 중 요청이 끝나면 다음 정기 요청은 등록된다
        jdbcTemplate.update("UPDATE raw.collect_request SET status = 'DONE'");
        assertThat(collectRequestService.registerScheduled(firstDay.plusDays(1)))
                .get().extracting(CollectRequest::unitCount).isEqualTo(6 * 25 * 3);
    }

    @Test
    @DisplayName("폴링은 오래된 PENDING 1건씩 RUNNING 으로 가져옴 : 성공")
    void claimNext_success_fifo() {
        // given
        CollectRequest first = register(List.of("APT_TRADE"), List.of(GANGNAM), "2024-01", "2024-01");
        CollectRequest second = register(List.of("APT_RENT"), List.of(GANGNAM), "2024-01", "2024-01");

        // when // then
        assertThat(collectRequestService.claimNext()).contains(first.collectRequestId());
        assertThat(collectRequestService.claimNext()).contains(second.collectRequestId());
        assertThat(collectRequestService.claimNext()).isEmpty();
        assertThat(requestRow(first)).containsEntry("status", "RUNNING");
    }

    @Test
    @DisplayName("기동 시 RUNNING 요청·job 을 FAILED 로 정리 : 성공")
    void recover_success() {
        // given
        CollectRequest request = register(List.of("APT_TRADE"), List.of(GANGNAM), "2024-01", "2024-01");
        collectRequestService.claimNext();
        jdbcTemplate.update("""
                INSERT INTO raw.collect_job (api_type, lawd_cd, deal_ymd, status, collect_request_id)
                VALUES ('APT_TRADE', ?, '202401', 'RUNNING', ?)
                """, GANGNAM, request.collectRequestId());

        // when
        new CollectStartupRecovery(collectRequestService, jobRepository, jobOperator).recover();

        // then
        assertThat(requestRow(request)).containsEntry("status", "FAILED")
                .containsEntry("error_message", CollectStartupRecovery.RESTART_MESSAGE);
        assertThat(jobStatuses(request)).containsExactly("11680 FAILED");
    }

    @Test
    @DisplayName("MolitApiType 필드 목록 = raw 테이블 API 컬럼 : 성공")
    void apiType_columnsMatchRawTables() {
        for (MolitApiType type : MolitApiType.values()) {
            String[] schemaTable = type.getRawTable().split("\\.");
            List<String> tableColumns = jdbcTemplate.queryForList("""
                    SELECT column_name FROM information_schema.columns
                    WHERE table_schema = ? AND table_name = ?
                      AND column_name NOT IN ('raw_id', 'collect_job_id', 'item_no', 'collected_at')
                    """, String.class, schemaTable[0], schemaTable[1]);
            assertThat(new HashSet<>(type.getColumns())).as(type.name()).isEqualTo(new HashSet<>(tableColumns));
        }
    }

    private CollectRequest register(List<String> types, List<String> sggCds, String from, String to) {
        return collectRequestService.register(new CollectRequestCreateRequestDto("MANUAL", types, sggCds,
                YearMonth.parse(from), YearMonth.parse(to), "테스트")).orElseThrow();
    }

    private void assertRegisterFails(List<String> types, List<String> sggCds, String from, String to,
                                     ErrorCode errorCode) {
        assertThatThrownBy(() -> register(types, sggCds, from, to))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(errorCode);
    }

    private JobExecution run(CollectRequest request) throws Exception {
        assertThat(collectRequestService.claimNext()).contains(request.collectRequestId());
        return jobOperator.start(collectJob, new JobParametersBuilder()
                .addLong(CollectJobConfig.PARAM_REQUEST_ID, request.collectRequestId())
                .toJobParameters());
    }

    private Map<String, Object> requestRow(CollectRequest request) {
        return jdbcTemplate.queryForMap(
                "SELECT status, error_message, batch_job_execution_id FROM raw.collect_request WHERE collect_request_id = ?",
                request.collectRequestId());
    }

    private List<String> jobStatuses(CollectRequest request) {
        return jdbcTemplate.queryForList(
                "SELECT lawd_cd || ' ' || status FROM raw.collect_job WHERE collect_request_id = ? ORDER BY 1",
                String.class, request.collectRequestId());
    }

    private static MolitPage page(int totalCount, List<Map<String, String>> items) {
        return new MolitPage("000", "OK", totalCount, items);
    }

    private static List<Map<String, String>> items(MolitApiType type, int count) {
        List<Map<String, String>> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Map<String, String> item = new LinkedHashMap<>();
            for (String field : type.getFields()) {
                item.put(field, field + i);
            }
            item.put("umdNm", " ");
            items.add(item);
        }
        return items;
    }
}
