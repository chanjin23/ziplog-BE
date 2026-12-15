package com.ziplog.batch.collect.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.ziplog.batch.collect.client.MolitApiClient;
import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.client.MolitPage;
import com.ziplog.batch.collect.dto.CollectRequest;
import com.ziplog.batch.collect.dto.CollectRequestCreateRequestDto;
import com.ziplog.batch.collect.dto.CollectUnit;
import com.ziplog.batch.collect.mapper.CoreLoadMapper;
import com.ziplog.batch.collect.service.CollectRequestService;
import com.ziplog.batch.collect.service.CoreLoadService;
import com.ziplog.batch.support.IntegrationTestSupport;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 2단계 정제 coreLoadStep 통합 테스트: 실제 PostgreSQL(테스트 DB) + API 클라이언트 목 (SDD-003 §10)
 */
class CoreLoadIntegrationTest extends IntegrationTestSupport {

    private static final String GANGNAM = "11680";
    private static final String SONGPA = "11710";
    private static final String OCT = "202410";

    @Autowired
    private CollectRequestService collectRequestService;
    @Autowired
    private CoreLoadService coreLoadService;
    @Autowired
    private JobOperator jobOperator;
    @Autowired
    private Job collectJob;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private MolitApiClient molitApiClient;
    @MockitoSpyBean
    private CoreLoadMapper coreLoadMapper;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.execute("""
                TRUNCATE core.trade, core.rent, core.building,
                         raw.molit_apt_trade_raw, raw.molit_apt_rent_raw, raw.molit_rh_trade_raw,
                         raw.molit_rh_rent_raw, raw.molit_offi_trade_raw, raw.molit_offi_rent_raw,
                         raw.collect_job, raw.collect_request
                """);
    }

    @Test
    @DisplayName("6종 수집 후 변환 규칙대로 core 적재, 변환 불가 행 제외 : 성공")
    void coreLoadStep_success_allTypes() throws Exception {
        // given
        stub(MolitApiType.APT_TRADE, GANGNAM,
                item(MolitApiType.APT_TRADE, "umdNm", "대치동", "aptNm", "테스트아파트", "jibun", "100",
                        "buildYear", "2005", "dealDay", "3", "dealAmount", "182,500", "excluUseAr", "84.966",
                        "floor", "12", "dealingGbn", "중개거래", "estateAgentSggNm", "서울 강남구",
                        "landLeaseholdGbn", "N"),
                item(MolitApiType.APT_TRADE, "umdNm", "대치동", "aptNm", "테스트아파트", "jibun", "100",
                        "dealDay", "17", "dealAmount", "179,000", "excluUseAr", "59.99", "floor", "3",
                        "aptDong", "101", "rgstDate", "24.12.20", "cdealType", "O", "cdealDay", "24.11.02",
                        "landLeaseholdGbn", "Y"),
                // 지번 공백, 없는 등기일(2월 30일), 층·건축년도 공백
                item(MolitApiType.APT_TRADE, "umdNm", "개포동", "aptNm", "개포아파트", "dealDay", "31",
                        "dealAmount", "50,000", "excluUseAr", "33", "rgstDate", "24.02.30"),
                // 행 제외: 금액 형식 오류 / 다른 달 / 다른 구
                item(MolitApiType.APT_TRADE, "umdNm", "대치동", "aptNm", "테스트아파트", "dealAmount", "없음",
                        "excluUseAr", "84.97"),
                item(MolitApiType.APT_TRADE, "umdNm", "대치동", "aptNm", "테스트아파트", "dealMonth", "9",
                        "dealAmount", "1,000", "excluUseAr", "84.97"),
                item(MolitApiType.APT_TRADE, "sggCd", SONGPA, "umdNm", "잠실동", "aptNm", "잠실아파트",
                        "dealAmount", "1,000", "excluUseAr", "84.97"));
        stub(MolitApiType.APT_RENT, GANGNAM,
                rent(MolitApiType.APT_RENT, "대치동", "테스트아파트", "95,000", "0", "aptSeq", "11680-0001",
                        "roadnm", "테스트로", "buildYear", "2005", "contractTerm", "24.11~26.11",
                        "contractType", "갱신", "useRRRight", "사용", "preDeposit", "90,000", "preMonthlyRent", "0"),
                rent(MolitApiType.APT_RENT, "대치동", "테스트아파트", "20,000", "150", "aptSeq", "11680-0001",
                        "contractTerm", "~26.10", "contractType", "신규"),
                rent(MolitApiType.APT_RENT, "대치동", "테스트아파트", "30,000", "100", "aptSeq", "11680-0001"));
        stub(MolitApiType.RH_TRADE, GANGNAM,
                item(MolitApiType.RH_TRADE, "umdNm", "역삼동", "mhouseNm", "빌라A", "jibun", "1176-1",
                        "buildYear", "1993", "dealAmount", "36,000", "excluUseAr", "36.75", "floor", "-1",
                        "rgstDate", "25.02.28"));
        stub(MolitApiType.RH_RENT, GANGNAM,
                rent(MolitApiType.RH_RENT, "역삼동", "빌라A", "2,000", "120", "jibun", "1176-1"));
        // 아파트와 같은 주소·이름이어도 오피스텔은 다른 건물 (SDD-002 D5)
        stub(MolitApiType.OFFI_TRADE, GANGNAM,
                item(MolitApiType.OFFI_TRADE, "umdNm", "대치동", "offiNm", "테스트아파트", "jibun", "100",
                        "buildYear", "2018", "dealAmount", "27,000", "excluUseAr", "22.001", "floor", "8"));
        stub(MolitApiType.OFFI_RENT, GANGNAM,
                rent(MolitApiType.OFFI_RENT, "대치동", "테스트아파트", "21,500", "15", "jibun", "100"));
        CollectRequest request = register(List.of("APT_TRADE", "APT_RENT", "RH_TRADE", "RH_RENT", "OFFI_TRADE",
                "OFFI_RENT"), List.of(GANGNAM));

        // when
        JobExecution execution = run(request);

        // then
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(jdbcTemplate.queryForList("""
                SELECT api_type || ' ' || loaded_count || ' ' || core_loaded_count
                FROM raw.collect_job WHERE core_applied_at IS NOT NULL ORDER BY api_type
                """, String.class))
                .containsExactly("APT_RENT 3 3", "APT_TRADE 6 3", "OFFI_RENT 1 1", "OFFI_TRADE 1 1",
                        "RH_RENT 1 1", "RH_TRADE 1 1");

        List<Map<String, Object>> trades = jdbcTemplate.queryForList("""
                SELECT t.house_type, b.building_nm, b.jibun, t.umd_nm, t.bjd_cd IS NOT NULL AS has_bjd, t.deal_ym,
                       t.deal_date, t.deal_amount, t.exclu_use_ar, t.floor, t.build_year, t.dealing_gbn,
                       t.estate_agent_sgg_nm, t.rgst_date, t.is_canceled, t.cancel_date, t.apt_dong,
                       t.is_land_leasehold
                FROM core.trade t JOIN core.building b USING (building_id)
                ORDER BY t.house_type, t.deal_date, t.deal_amount
                """);
        assertThat(trades).hasSize(5);
        assertThat(trades.get(0)).containsAllEntriesOf(row(
                "house_type", "APT", "building_nm", "테스트아파트", "jibun", "100", "umd_nm", "대치동",
                "has_bjd", true, "deal_ym", OCT, "deal_date", date(2024, 10, 3), "deal_amount", 182500L,
                "exclu_use_ar", new BigDecimal("84.97"), "floor", 12, "build_year", 2005,
                "dealing_gbn", "중개거래", "estate_agent_sgg_nm", "서울 강남구", "rgst_date", null,
                "is_canceled", false, "cancel_date", null, "apt_dong", null, "is_land_leasehold", false));
        assertThat(trades.get(1)).containsAllEntriesOf(row(
                "deal_date", date(2024, 10, 17), "rgst_date", date(2024, 12, 20), "is_canceled", true,
                "cancel_date", date(2024, 11, 2), "apt_dong", "101", "is_land_leasehold", true, "dealing_gbn", null));
        assertThat(trades.get(2)).containsAllEntriesOf(row(
                "building_nm", "개포아파트", "jibun", "", "deal_amount", 50000L, "exclu_use_ar", new BigDecimal("33.00"),
                "floor", null, "build_year", null, "rgst_date", null));
        assertThat(trades.get(3)).containsAllEntriesOf(row(
                "house_type", "OFFICETEL", "exclu_use_ar", new BigDecimal("22.00"), "rgst_date", null,
                "apt_dong", null, "is_land_leasehold", null));
        assertThat(trades.get(4)).containsAllEntriesOf(row(
                "house_type", "VILLA", "floor", -1, "rgst_date", date(2025, 2, 28), "is_land_leasehold", null));

        List<Map<String, Object>> rents = jdbcTemplate.queryForList("""
                SELECT house_type, rent_type, deposit, monthly_rent, contract_type, contract_start_ym, contract_end_ym,
                       is_rr_right_used, pre_deposit, pre_monthly_rent, build_year
                FROM core.rent ORDER BY house_type, deposit DESC
                """);
        assertThat(rents).containsExactly(
                row("house_type", "APT", "rent_type", "JEONSE", "deposit", 95000L, "monthly_rent", 0L,
                        "contract_type", "RENEWAL", "contract_start_ym", "202411", "contract_end_ym", "202611",
                        "is_rr_right_used", true, "pre_deposit", 90000L, "pre_monthly_rent", 0L,
                        "build_year", 2005),
                row("house_type", "APT", "rent_type", "WOLSE", "deposit", 30000L, "monthly_rent", 100L,
                        "contract_type", null, "contract_start_ym", null, "contract_end_ym", null,
                        "is_rr_right_used", null, "pre_deposit", null, "pre_monthly_rent", null,
                        "build_year", null),
                row("house_type", "APT", "rent_type", "WOLSE", "deposit", 20000L, "monthly_rent", 150L,
                        "contract_type", "NEW", "contract_start_ym", null, "contract_end_ym", "202610",
                        "is_rr_right_used", false, "pre_deposit", null, "pre_monthly_rent", null,
                        "build_year", null),
                row("house_type", "OFFICETEL", "rent_type", "WOLSE", "deposit", 21500L, "monthly_rent", 15L,
                        "contract_type", null, "contract_start_ym", null, "contract_end_ym", null,
                        "is_rr_right_used", null, "pre_deposit", null, "pre_monthly_rent", null,
                        "build_year", null),
                row("house_type", "VILLA", "rent_type", "WOLSE", "deposit", 2000L, "monthly_rent", 120L,
                        "contract_type", null, "contract_start_ym", null, "contract_end_ym", null,
                        "is_rr_right_used", null, "pre_deposit", null, "pre_monthly_rent", null,
                        "build_year", null));

        // 건물: 매매·전월세가 한 행을 쓰고, 오피스텔은 같은 주소여도 따로. build_year 는 먼저 비어 있던 값을 나중에 채운다
        assertThat(jdbcTemplate.queryForList("""
                SELECT house_type || ' ' || building_nm || ' ' || coalesce(apt_seq, '-') || ' '
                       || coalesce(road_nm, '-') || ' ' || coalesce(build_year::text, '-') || ' '
                       || (bjd_cd IS NOT NULL) || ' ' || first_seen_ym || ' ' || last_seen_ym
                FROM core.building ORDER BY house_type, building_nm
                """, String.class))
                .containsExactly(
                        "APT 개포아파트 - - - true 202410 202410",
                        "APT 테스트아파트 11680-0001 테스트로 2005 true 202410 202410",
                        "OFFICETEL 테스트아파트 - - 2018 true 202410 202410",
                        "VILLA 빌라A - - 1993 true 202410 202410");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(DISTINCT building_id) FROM (
                    SELECT building_id FROM core.trade WHERE house_type = 'APT' AND umd_nm = '대치동'
                    UNION ALL
                    SELECT building_id FROM core.rent WHERE house_type = 'APT')
                """, Long.class)).isEqualTo(1L);
    }

    @Test
    @DisplayName("같은 단위를 다시 수집하면 최신 스냅샷으로 교체, 둘 다 대기면 최신만 반영 : 성공")
    void coreLoadStep_success_replaceWithLatest() throws Exception {
        // given: 첫 수집 2건 → 재수집 1건
        stub(MolitApiType.APT_TRADE, GANGNAM, trade("10,000"), trade("20,000"));
        run(register(List.of("APT_TRADE"), List.of(GANGNAM)));
        stub(MolitApiType.APT_TRADE, GANGNAM, trade("30,000"));

        // when
        run(register(List.of("APT_TRADE"), List.of(GANGNAM)));

        // then
        assertThat(jdbcTemplate.queryForList("SELECT deal_amount FROM core.trade", Long.class))
                .containsExactly(30000L);
        assertThat(jobCoreCounts()).containsExactly("2", "1");

        // given: 규칙 변경 후 재정제 (D25) — 두 job 이 모두 대기
        jdbcTemplate.update("UPDATE raw.collect_job SET core_applied_at = NULL, core_loaded_count = NULL");
        jdbcTemplate.update("DELETE FROM core.trade");

        // when
        boolean loaded = coreLoadService.load(new CollectUnit(MolitApiType.APT_TRADE, GANGNAM, YearMonth.of(2024, 10)));

        // then: 최신 job 만 적재, 옛 job 은 표시만
        assertThat(loaded).isTrue();
        assertThat(jdbcTemplate.queryForList("SELECT deal_amount FROM core.trade", Long.class))
                .containsExactly(30000L);
        assertThat(jobCoreCounts()).containsExactly("null", "1");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM raw.collect_job WHERE core_applied_at IS NULL", Long.class)).isZero();
    }

    @Test
    @DisplayName("아파트 교체가 같은 구·월의 빌라 거래를 지우지 않음 : 성공")
    void coreLoadStep_success_houseTypeIsolated() throws Exception {
        // given
        stub(MolitApiType.APT_TRADE, GANGNAM, trade("10,000"));
        stub(MolitApiType.RH_TRADE, GANGNAM, item(MolitApiType.RH_TRADE, "umdNm", "역삼동", "mhouseNm", "빌라A",
                "dealAmount", "5,000", "excluUseAr", "30"));
        run(register(List.of("APT_TRADE", "RH_TRADE"), List.of(GANGNAM)));
        stub(MolitApiType.APT_TRADE, GANGNAM, trade("40,000"));

        // when
        run(register(List.of("APT_TRADE"), List.of(GANGNAM)));

        // then
        assertThat(jdbcTemplate.queryForList(
                "SELECT house_type || ' ' || deal_amount FROM core.trade ORDER BY house_type", String.class))
                .containsExactly("APT 40000", "VILLA 5000");
    }

    @Test
    @DisplayName("다른 건물이 이미 쓰는 aptSeq 는 채우지 않음 : 성공")
    void coreLoadStep_success_aptSeqConflict() throws Exception {
        // given
        jdbcTemplate.update("""
                INSERT INTO core.building (house_type, sgg_cd, umd_nm, jibun, building_nm, apt_seq,
                                           first_seen_ym, last_seen_ym)
                VALUES ('APT', '11680', '대치동', '999', '다른아파트', '11680-0001', '202409', '202409')
                """);
        stub(MolitApiType.APT_RENT, GANGNAM, rent(MolitApiType.APT_RENT, "대치동", "테스트아파트", "95,000", "0",
                "aptSeq", "11680-0001", "roadnm", "테스트로"));

        // when
        run(register(List.of("APT_RENT"), List.of(GANGNAM)));

        // then
        assertThat(jdbcTemplate.queryForMap(
                "SELECT apt_seq, road_nm FROM core.building WHERE building_nm = '테스트아파트'"))
                .containsEntry("apt_seq", null).containsEntry("road_nm", "테스트로");
    }

    @Test
    @DisplayName("한 단위 반영이 실패해도 다른 단위는 반영, 실패 단위는 대기로 남음 : 요청 FAILED")
    void coreLoadStep_fail_unitIsolated() throws Exception {
        // given
        stub(MolitApiType.APT_TRADE, GANGNAM, trade("10,000"));
        stub(MolitApiType.APT_TRADE, SONGPA, item(MolitApiType.APT_TRADE, "sggCd", SONGPA, "umdNm", "잠실동",
                "aptNm", "잠실아파트", "dealAmount", "20,000", "excluUseAr", "84.97"));
        doThrow(new IllegalStateException("테스트 실패")).when(coreLoadMapper)
                .insertTrades(argThat(unit -> unit != null && SONGPA.equals(unit.lawdCd())), anyLong());
        CollectRequest request = register(List.of("APT_TRADE"), List.of(GANGNAM, SONGPA));

        // when
        JobExecution execution = run(request);

        // then
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(jdbcTemplate.queryForMap(
                "SELECT status, error_message FROM raw.collect_request WHERE collect_request_id = ?",
                request.collectRequestId()))
                .containsEntry("status", "FAILED")
                .hasEntrySatisfying("error_message", message -> assertThat((String) message)
                        .contains("COLLECT-004").contains("정제 실패 단위 1개"));
        assertThat(jdbcTemplate.queryForList("""
                SELECT lawd_cd || ' ' || (core_applied_at IS NOT NULL) FROM raw.collect_job ORDER BY lawd_cd
                """, String.class))
                .containsExactly("11680 true", "11710 false");
        // 실패 단위는 building upsert 까지 롤백된다
        assertThat(jdbcTemplate.queryForList("SELECT sgg_cd FROM core.building", String.class))
                .containsExactly(GANGNAM);
        assertThat(jdbcTemplate.queryForList("SELECT sgg_cd FROM core.trade", String.class))
                .containsExactly(GANGNAM);
    }

    @Test
    @DisplayName("진행 위치 키 변환 : 성공")
    void cursor_success_roundTrip() {
        CollectUnit unit = new CollectUnit(MolitApiType.OFFI_RENT, GANGNAM, YearMonth.of(2024, 3));

        assertThat(CoreLoadTasklet.toCursor(unit)).isEqualTo("OFFI_RENT:11680:202403");
        assertThat(CoreLoadTasklet.fromCursor(CoreLoadTasklet.toCursor(unit))).isEqualTo(unit);
        assertThat(CoreLoadTasklet.fromCursor(null)).isNull();
    }

    private CollectRequest register(List<String> types, List<String> sggCds) {
        return collectRequestService.register(new CollectRequestCreateRequestDto("MANUAL", types, sggCds,
                YearMonth.of(2024, 10), YearMonth.of(2024, 10), "테스트")).orElseThrow();
    }

    private JobExecution run(CollectRequest request) throws Exception {
        assertThat(collectRequestService.claimNext()).contains(request.collectRequestId());
        return jobOperator.start(collectJob, new JobParametersBuilder()
                .addLong(CollectJobConfig.PARAM_REQUEST_ID, request.collectRequestId())
                .toJobParameters());
    }

    @SafeVarargs
    private void stub(MolitApiType type, String sggCd, Map<String, String>... items) {
        when(molitApiClient.fetchPage(type, sggCd, OCT, 1))
                .thenReturn(new MolitPage("000", "OK", items.length, List.of(items)));
    }

    private List<String> jobCoreCounts() {
        return jdbcTemplate.queryForList(
                "SELECT coalesce(core_loaded_count::text, 'null') FROM raw.collect_job ORDER BY collect_job_id",
                String.class);
    }

    // 모든 필드 공백(" ") + 강남 2024-10-01 기본값에 덮어쓴다
    private static Map<String, String> item(MolitApiType type, String... fieldValues) {
        Map<String, String> item = new LinkedHashMap<>();
        type.getFields().forEach(field -> item.put(field, " "));
        item.put("sggCd", GANGNAM);
        item.put("dealYear", "2024");
        item.put("dealMonth", "10");
        item.put("dealDay", "1");
        for (int i = 0; i < fieldValues.length; i += 2) {
            item.put(fieldValues[i], fieldValues[i + 1]);
        }
        return item;
    }

    private static Map<String, String> trade(String dealAmount) {
        return item(MolitApiType.APT_TRADE, "umdNm", "대치동", "aptNm", "테스트아파트", "jibun", "100",
                "dealAmount", dealAmount, "excluUseAr", "84.97");
    }

    private static Map<String, String> rent(MolitApiType type, String umdNm, String buildingNm, String deposit,
                                            String monthlyRent, String... fieldValues) {
        String nameField = switch (type) {
            case APT_RENT -> "aptNm";
            case RH_RENT -> "mhouseNm";
            default -> "offiNm";
        };
        Map<String, String> item = item(type, fieldValues);
        item.put("umdNm", umdNm);
        item.put(nameField, buildingNm);
        item.putIfAbsent("jibun", "100");
        if (item.get("jibun").isBlank()) {
            item.put("jibun", "100");
        }
        item.put("deposit", deposit);
        item.put("monthlyRent", monthlyRent);
        if (item.get("excluUseAr").isBlank()) {
            item.put("excluUseAr", "84.97");
        }
        return item;
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put((String) keyValues[i], keyValues[i + 1]);
        }
        return row;
    }

    private static Date date(int year, int month, int day) {
        return Date.valueOf(LocalDate.of(year, month, day));
    }
}
