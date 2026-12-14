package com.ziplog.api.stat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import com.ziplog.api.building.service.BuildingService;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.service.RegionService;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto;
import com.ziplog.api.support.IntegrationTestSupport;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

/**
 * 4.7·4.10 월 부담액을 sql/building-stat.sql 픽스처로 검증한다. 월 부담액 = 월세 + 보증금 × 금리 ÷ 100 ÷ 12, 거래마다 계산 후 중위값.
 * <pre>
 * 역삼동 전세 보증금 [15000, 30000, 30000, 32000, 34000, 36000, 60000, 66000, 70000, 72000] (10건)
 *   금리 4% → 보증금 ÷ 300, 중위 (34000 + 36000) / 2 / 300 = 116.67 → 117 / 금리 3% → ÷ 400 = 87.5 → 88 (반올림)
 * 역삼동 월세 d3 (서울 최다): 다아파트 100 + 8000/300 = 126.67, 120 + 9000/300 = 150 → 138.33 → 138
 * 역삼래미안 전세 [30000, 60000, 66000, 70000, 72000] → 66000 / 300 = 220, 월세 d2 3000/150 → 150 + 10 = 160
 * </pre>
 */
@Sql(scripts = {"/sql/cleanup.sql", "/sql/building-stat.sql"})
@Sql(scripts = "/sql/cleanup.sql", executionPhase = AFTER_TEST_METHOD)
class MonthlyCostServiceTest extends IntegrationTestSupport {

    private static final String YEOKSAM = "1168010100";
    private static final long RAEMIAN = 9301L;

    @Autowired
    private RegionService regionService;

    @Autowired
    private BuildingService buildingService;

    @Test
    @DisplayName("동 월 부담액 추정 : 성공 - 기본 금리 4%, 월세는 서울 최다 구간 d3")
    void getDongMonthlyCosts_success() {
        // when
        MonthlyCostResponseDto result = regionService.getDongMonthlyCosts(YEOKSAM, null, filter(null));

        // then
        assertThat(result.getRate()).isEqualByComparingTo("4.0");
        assertThat(result.getJeonse().getMedian()).isEqualTo(117L);
        assertThat(result.getJeonse().getCount()).isEqualTo(10);
        assertThat(result.getWolse().getDep()).isEqualTo(DepositBand.D3);
        assertThat(result.getWolse().getMedian()).isEqualTo(138L);
        assertThat(result.getWolse().getCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("동 월 부담액 추정 : 성공 - 금리 지정, 0.5 는 올림, 금리 0 이면 월세 그대로")
    void getDongMonthlyCosts_success_rate() {
        // when
        MonthlyCostResponseDto three = regionService.getDongMonthlyCosts(YEOKSAM, new BigDecimal("3.0"), filter(null));
        MonthlyCostResponseDto zero = regionService.getDongMonthlyCosts(YEOKSAM, BigDecimal.ZERO, filter("d1"));

        // then
        assertThat(three.getJeonse().getMedian()).isEqualTo(88L);
        assertThat(zero.getJeonse().getMedian()).isZero();
        assertThat(zero.getWolse().getDep()).isEqualTo(DepositBand.D1);
        assertThat(zero.getWolse().getMedian()).isEqualTo(200L);
    }

    @Test
    @DisplayName("동 월 부담액 추정 : 실패 - 금리 범위 밖, 없는 동")
    void getDongMonthlyCosts_fail() {
        assertThatThrownBy(() -> regionService.getDongMonthlyCosts(YEOKSAM, new BigDecimal("20.1"), filter(null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
        assertThatThrownBy(() -> regionService.getDongMonthlyCosts(YEOKSAM, new BigDecimal("-1"), filter(null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
        assertThatThrownBy(() -> regionService.getDongMonthlyCosts("1168000000", null, filter(null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DONG_NOT_FOUND_BY_BJD_CD);
    }

    @Test
    @DisplayName("건물 월 부담액 추정 : 성공 - 건물 거래로 같은 계산")
    void getBuildingMonthlyCosts_success() {
        // when
        MonthlyCostResponseDto result = buildingService.getMonthlyCosts(RAEMIAN, null, filter("d2"));

        // then
        assertThat(result.getJeonse().getMedian()).isEqualTo(220L);
        assertThat(result.getJeonse().getCount()).isEqualTo(5);
        assertThat(result.getWolse().getDep()).isEqualTo(DepositBand.D2);
        assertThat(result.getWolse().getMedian()).isEqualTo(160L);
        assertThat(result.getWolse().getCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("건물 월 부담액 추정 : 실패 - 없는 건물")
    void getBuildingMonthlyCosts_fail_notFound() {
        assertThatThrownBy(() -> buildingService.getMonthlyCosts(1L, null, filter(null)))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.BUILDING_NOT_FOUND_BY_ID);
    }

    private static FilterRequestDto filter(String dep) {
        return new FilterRequestDto(null, null, null, null, null, dep);
    }
}
