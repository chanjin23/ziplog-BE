package com.ziplog.api.region.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.dto.DongDetailResponseDto;
import com.ziplog.api.region.dto.DongListResponseDto;
import com.ziplog.api.region.dto.GuDetailResponseDto;
import com.ziplog.api.region.dto.GuListResponseDto;
import com.ziplog.api.region.dto.SeoulSummaryResponseDto;
import com.ziplog.api.stat.dto.Stat;
import com.ziplog.api.stat.dto.TrendPoint;
import com.ziplog.api.stat.dto.WolseBandStat;
import com.ziplog.api.support.IntegrationTestSupport;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

/**
 * 4.2~4.6 집계를 sql/region-stat.sql 픽스처로 검증한다. 기대값은 픽스처에서 손으로 계산했다.
 * 12개월 = 2025-12 ~ 2026-11. 기본 필터는 갱신 제외(계약구분 NULL 은 신규), 해제 거래 제외
 * <pre>
 * 매매  서울 [30000, 80000, 90000, 100000, 120000, 150000, 200000] → 100000 / 강남 (방배 제외) → 95000 / 역삼 [30000, 90000, 100000, 120000] → 95000
 * 전세  서울·강남 [40000, 50000, 60000] → 50000 / 역삼 [50000, 60000] → 55000 (갱신 포함 + 70000 → 60000)
 * 월세  서울 d1 [60, 70, 100] → 70, d2 [80, 90, 95, 110] → 92.5 → 93 (반올림), d3 [150] → 150 → 서울 최다 구간 d2
 * </pre>
 */
@Sql(scripts = {"/sql/cleanup.sql", "/sql/region-stat.sql"})
@Sql(scripts = "/sql/cleanup.sql", executionPhase = AFTER_TEST_METHOD)
class RegionStatServiceTest extends IntegrationTestSupport {

    private static final String GANGNAM = "11680";
    private static final String SEOCHO = "11650";
    private static final String YEOKSAM = "1168010100";
    private static final String GAEPO = "1168010300";
    private static final String BANGBAE = "1165010100";

    @Autowired
    private RegionService regionService;

    @Test
    @DisplayName("서울 전체 요약 조회 : 성공 - 중위값·건수, 월세 짝수 개 중위값은 반올림")
    void getSeoulSummary_success() {
        // when
        SeoulSummaryResponseDto result = regionService.getSeoulSummary(filter());

        // then
        assertThat(result.getPeriod().getFrom()).isEqualTo(YearMonth.of(2025, 12));
        assertThat(result.getPeriod().getTo()).isEqualTo(YearMonth.of(2026, 11));
        assertStat(result.getSale(), 100000L, 7);
        assertStat(result.getJeonse(), 50000L, 3);
        assertThat(result.getWolse().getBands())
                .extracting(WolseBandStat::getDep, band -> band.getStat().getMedian(), band -> band.getStat().getCount())
                .containsExactly(tuple(DepositBand.D1, 70L, 3L), tuple(DepositBand.D2, 93L, 4L),
                        tuple(DepositBand.D3, 150L, 1L));
        assertThat(result.getTradeCount()).isEqualTo(18);
    }

    @Test
    @DisplayName("서울 전체 요약 조회 : 성공 - renew=1 이면 갱신 계약 포함")
    void getSeoulSummary_success_renewIncluded() {
        // when
        SeoulSummaryResponseDto result = regionService.getSeoulSummary(
                new FilterRequestDto(null, null, null, "1", null, null));

        // then
        assertStat(result.getJeonse(), 55000L, 4);
    }

    @Test
    @DisplayName("구별 지표 목록 조회 : 성공 - 25개 구 전부, 거래 없는 구는 count 0")
    void getGus_success_jeonse() {
        // when
        GuListResponseDto result = regionService.getGus(filter());

        // then
        assertThat(result.getDeal()).isEqualTo(DealType.JEONSE);
        assertThat(result.getDep()).isNull();
        assertThat(result.getItems()).hasSize(25);
        assertThat(result.getItems().get(0).getSggCd()).isEqualTo("11110");
        GuListResponseDto.Item gangnam = guItem(result, GANGNAM);
        assertThat(gangnam.getName()).isEqualTo("강남구");
        assertStat(gangnam.getStat(), 50000L, 3);
        assertStat(guItem(result, SEOCHO).getStat(), null, 0);
    }

    @Test
    @DisplayName("구별 지표 목록 조회 : 성공 - deal=wolse 이고 dep 가 없으면 서울 최다 구간(d2)")
    void getGus_success_wolseDefaultDep() {
        // when
        GuListResponseDto result = regionService.getGus(new FilterRequestDto(null, null, null, null, "wolse", null));

        // then
        assertThat(result.getDep()).isEqualTo(DepositBand.D2);
        assertStat(guItem(result, GANGNAM).getStat(), 90L, 3);
        assertStat(guItem(result, SEOCHO).getStat(), 95L, 1);
    }

    @Test
    @DisplayName("구 상세 조회 : 성공 - 머리글, 법정동 매칭 실패 거래는 구 집계에 포함, 24개월 추이")
    void getGu_success() {
        // when
        GuDetailResponseDto result = regionService.getGu(GANGNAM, filter());

        // then
        assertThat(result.getName()).isEqualTo("강남구");
        assertThat(result.getDongCount()).isEqualTo(14);
        assertThat(result.getTradeCount24m()).isEqualTo(19);
        assertStat(result.getCards().getSale().getStat(), 95000L, 6);
        assertStat(result.getCards().getJeonse().getStat(), 50000L, 3);
        assertThat(result.getCards().getWolse().getTrendDep()).isEqualTo(DepositBand.D2);

        List<TrendPoint> saleTrend = result.getCards().getSale().getTrend();
        assertThat(saleTrend).hasSize(24);
        assertThat(saleTrend.get(0).getYm()).isEqualTo(YearMonth.of(2024, 12));
        assertThat(trendPoint(saleTrend, 2025, 11)).extracting(TrendPoint::getMedian, TrendPoint::getCount)
                .containsExactly(70000L, 1L);
        assertThat(trendPoint(saleTrend, 2025, 10)).extracting(TrendPoint::getMedian, TrendPoint::getCount)
                .containsExactly(null, 0L);
        assertThat(saleTrend.get(23)).extracting(TrendPoint::getMedian, TrendPoint::isReporting)
                .containsExactly(100000L, true);
        assertThat(saleTrend.subList(0, 23)).noneMatch(TrendPoint::isReporting);
        assertThat(trendPoint(result.getCards().getWolse().getTrend(), 2026, 9).getMedian()).isEqualTo(80L);
    }

    @Test
    @DisplayName("구 상세 조회 : 실패 - 없는 구")
    void getGu_fail_notFound() {
        // when, then
        assertThatThrownBy(() -> regionService.getGu("99999", filter()))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.REGION_NOT_FOUND_BY_SGG_CD);
    }

    @Test
    @DisplayName("동별 지표 목록 조회 : 성공 - 구 지정이면 활성 동 전부 bjdCd 순")
    void getDongs_success_inGu() {
        // when
        DongListResponseDto result = regionService.getDongs(GANGNAM, 0, null, null, filter());

        // then
        assertThat(result.getItems()).hasSize(14);
        assertThat(result.getItems()).extracting(DongListResponseDto.Item::getBjdCd).isSorted();
        assertStat(dongItem(result, YEOKSAM).getStat(), 55000L, 2);
        assertStat(dongItem(result, GAEPO).getStat(), 40000L, 1);
        assertThat(dongItem(result, YEOKSAM).getGuName()).isEqualTo("강남구");
    }

    @Test
    @DisplayName("동별 지표 목록 조회 : 성공 - 구 지정 + minCount")
    void getDongs_success_inGuMinCount() {
        // when
        DongListResponseDto result = regionService.getDongs(GANGNAM, 2, null, null, filter());

        // then
        assertThat(result.getItems()).extracting(DongListResponseDto.Item::getBjdCd).containsExactly(YEOKSAM);
    }

    @Test
    @DisplayName("동별 지표 목록 조회 : 성공 - 서울 전체 정렬(high / low / count)과 limit")
    void getDongs_success_seoulSorted() {
        // given
        FilterRequestDto sale = new FilterRequestDto(null, null, null, null, "sale", null);

        // when
        DongListResponseDto high = regionService.getDongs(null, 0, "high", 2, sale);
        DongListResponseDto low = regionService.getDongs(null, 0, "low", 2, sale);
        DongListResponseDto count = regionService.getDongs(null, 0, "count", 1, sale);
        DongListResponseDto lowMin2 = regionService.getDongs(null, 2, "low", 5, sale);

        // then
        assertThat(high.getItems()).extracting(DongListResponseDto.Item::getBjdCd).containsExactly(BANGBAE, YEOKSAM);
        assertThat(low.getItems()).extracting(DongListResponseDto.Item::getBjdCd).containsExactly(GAEPO, YEOKSAM);
        assertThat(count.getItems()).extracting(DongListResponseDto.Item::getBjdCd).containsExactly(YEOKSAM);
        assertThat(lowMin2.getItems()).extracting(DongListResponseDto.Item::getBjdCd).containsExactly(YEOKSAM);
    }

    @Test
    @DisplayName("동별 지표 목록 조회 : 실패 - 구 없이 sort·limit 누락 또는 limit 범위 밖")
    void getDongs_fail_missingSortOrLimit() {
        // when, then
        assertThatThrownBy(() -> regionService.getDongs(null, 0, null, 5, filter()))
                .isInstanceOf(GlobalException.class);
        assertThatThrownBy(() -> regionService.getDongs(null, 0, "low", null, filter()))
                .isInstanceOf(GlobalException.class);
        assertThatThrownBy(() -> regionService.getDongs(null, 0, "low", 51, filter()))
                .isInstanceOf(GlobalException.class);
        assertThatThrownBy(() -> regionService.getDongs(null, 0, "cheap", 5, filter()))
                .isInstanceOf(GlobalException.class);
    }

    @Test
    @DisplayName("동 상세 조회 : 성공 - 머리글, 카드, 요청 dep 로 월세 추이")
    void getDong_success() {
        // when
        DongDetailResponseDto result = regionService.getDong(YEOKSAM,
                new FilterRequestDto(null, null, null, null, null, "d1"));

        // then
        assertThat(result.getName()).isEqualTo("역삼동");
        assertThat(result.getGuName()).isEqualTo("강남구");
        assertThat(result.getBuildingCount()).isEqualTo(2);
        assertThat(result.getTradeCount24m()).isEqualTo(14);
        assertStat(result.getCards().getSale().getStat(), 95000L, 4);
        assertStat(result.getCards().getJeonse().getStat(), 55000L, 2);
        assertThat(result.getCards().getWolse().getBands())
                .extracting(WolseBandStat::getDep, band -> band.getStat().getMedian(), band -> band.getStat().getCount())
                .containsExactly(tuple(DepositBand.D1, 70L, 3L), tuple(DepositBand.D2, 80L, 1L),
                        tuple(DepositBand.D3, 150L, 1L));
        assertThat(result.getCards().getWolse().getTrendDep()).isEqualTo(DepositBand.D1);
        List<TrendPoint> wolseTrend = result.getCards().getWolse().getTrend();
        assertThat(wolseTrend.get(0)).extracting(TrendPoint::getMedian, TrendPoint::getCount).containsExactly(50L, 1L);
        assertThat(trendPoint(wolseTrend, 2026, 10).getMedian()).isEqualTo(100L);
    }

    @Test
    @DisplayName("동 상세 조회 : 성공 - 유형·크기 필터, 경계값(보증금 1000 은 d1, 1001 은 d2)")
    void getDong_success_filters() {
        // when
        DongDetailResponseDto apt = regionService.getDong(YEOKSAM,
                new FilterRequestDto("apt", null, null, null, null, null));
        DongDetailResponseDto twoRoom = regionService.getDong(YEOKSAM,
                new FilterRequestDto(null, "r2", null, null, null, null));
        DongDetailResponseDto renew = regionService.getDong(YEOKSAM,
                new FilterRequestDto(null, null, null, "1", null, null));

        // then
        assertStat(apt.getCards().getSale().getStat(), 100000L, 3);
        assertStat(twoRoom.getCards().getSale().getStat(), 30000L, 1);
        assertStat(renew.getCards().getJeonse().getStat(), 60000L, 3);
        assertThat(apt.getCards().getWolse().getBands().get(0).getStat().getMedian()).isEqualTo(70L);
    }

    @Test
    @DisplayName("동 상세 조회 : 실패 - 읍면동이 아니거나 서울이 아닌 법정동")
    void getDong_fail_notFound() {
        // when, then
        assertThatThrownBy(() -> regionService.getDong("1168000000", filter()))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DONG_NOT_FOUND_BY_BJD_CD);
        assertThatThrownBy(() -> regionService.getDong("2611010100", filter()))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DONG_NOT_FOUND_BY_BJD_CD);
    }

    private static FilterRequestDto filter() {
        return new FilterRequestDto(null, null, null, null, null, null);
    }

    private static void assertStat(Stat stat, Long median, long count) {
        assertThat(stat.getMedian()).isEqualTo(median);
        assertThat(stat.getCount()).isEqualTo(count);
        assertThat(stat.isSampleShortage()).isEqualTo(count < 5);
    }

    private static GuListResponseDto.Item guItem(GuListResponseDto result, String sggCd) {
        return result.getItems().stream().filter(item -> item.getSggCd().equals(sggCd)).findFirst().orElseThrow();
    }

    private static DongListResponseDto.Item dongItem(DongListResponseDto result, String bjdCd) {
        return result.getItems().stream().filter(item -> item.getBjdCd().equals(bjdCd)).findFirst().orElseThrow();
    }

    private static TrendPoint trendPoint(List<TrendPoint> trend, int year, int month) {
        return trend.stream().filter(point -> point.getYm().equals(YearMonth.of(year, month))).findFirst().orElseThrow();
    }
}
