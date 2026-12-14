package com.ziplog.api.budget.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto;
import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto.Gu;
import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto.Item;
import com.ziplog.api.budget.dto.BudgetSearchRequestDto;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.JeonseRatioLevel;
import com.ziplog.api.common.code.RatioBasis;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.support.IntegrationTestSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

/**
 * 4.12 예산 추천을 sql/region-stat.sql 픽스처로 검증한다 (12개월 2025-12 ~ 2026-11, 갱신 제외, 해제 제외).
 * <pre>
 * 매매 ≤ 100000: 역삼 [30000(빌라), 90000, 100000] → 3건 90000, 주 유형 아파트 / 개포 [80000] / 방배 150000·미매칭 200000 은 초과
 * 매매 ≤ 200000: 역삼 4건 95000, 개포 1건 80000, 방배 1건 150000, 강남 구 건수 6 (미매칭 포함), 서초 1
 * 월세 보증금 ≤ 3000·월세 ≤ 100: 역삼 [60, 70, 80, 100] → 75, 개포 [90], 방배 [95]
 * 역삼 아파트 전세가율 (동 기준, r3): 전세 [50000, 60000] → 55000 ÷ 매매 [90000, 100000, 120000] → 100000 = 0.55
 * </pre>
 */
@Sql(scripts = {"/sql/cleanup.sql", "/sql/region-stat.sql"})
@Sql(scripts = "/sql/cleanup.sql", executionPhase = AFTER_TEST_METHOD)
class BudgetServiceTest extends IntegrationTestSupport {

    private static final String YEOKSAM = "1168010100";
    private static final String GAEPO = "1168010300";
    private static final String BANGBAE = "1165010100";

    @Autowired
    private BudgetService budgetService;

    @Test
    @DisplayName("예산으로 동 찾기 : 성공 - 매매 예산 안 거래 많은 순, 주 유형·참고 전세가율·구별 건수")
    void getRecommendations_success_sale() {
        // when
        BudgetRecommendationResponseDto result = budgetService.getRecommendations(filter("sale"),
                budget(100000L, null, null, null, null));

        // then
        assertThat(result.getDeal()).isEqualTo(DealType.SALE);
        assertThat(result.getTotalCount()).isEqualTo(2);
        assertThat(result.getItems())
                .extracting(Item::getRank, Item::getBjdCd, Item::getCount, Item::getMedian, Item::isSampleShortage,
                        Item::getMainHouseType)
                .containsExactly(tuple(1, YEOKSAM, 3L, 90000L, true, HouseType.APT),
                        tuple(2, GAEPO, 1L, 80000L, true, HouseType.APT));

        Item yeoksam = result.getItems().get(0);
        assertThat(yeoksam.getDongName()).isEqualTo("역삼동");
        assertThat(yeoksam.getSggCd()).isEqualTo("11680");
        assertThat(yeoksam.getGuName()).isEqualTo("강남구");
        assertThat(yeoksam.getJeonseRatio().getRatio()).isEqualByComparingTo("0.55");
        assertThat(yeoksam.getJeonseRatio().getLevel()).isEqualTo(JeonseRatioLevel.NORMAL);
        assertThat(yeoksam.getJeonseRatio().getBasis()).isEqualTo(RatioBasis.DONG);

        assertThat(result.getGus()).hasSize(25);
        assertThat(result.getGus()).filteredOn(gu -> gu.getSggCd().equals("11680")).extracting(Gu::getCount).containsExactly(4L);
        assertThat(result.getGus()).filteredOn(gu -> gu.getSggCd().equals("11650")).extracting(Gu::getCount).containsExactly(0L);
    }

    @Test
    @DisplayName("예산으로 동 찾기 : 성공 - 중위값 낮은 순, 같은 건수는 bjdCd 순, limit, 미매칭 거래는 구 건수에만")
    void getRecommendations_success_sortLimit() {
        // when
        BudgetRecommendationResponseDto low = budgetService.getRecommendations(filter("sale"),
                budget(200000L, null, null, "low", null));
        BudgetRecommendationResponseDto count = budgetService.getRecommendations(filter("sale"),
                budget(200000L, null, null, null, null));
        BudgetRecommendationResponseDto one = budgetService.getRecommendations(filter("sale"),
                budget(200000L, null, null, null, 1));

        // then
        assertThat(low.getItems()).extracting(Item::getBjdCd, Item::getMedian)
                .containsExactly(tuple(GAEPO, 80000L), tuple(YEOKSAM, 95000L), tuple(BANGBAE, 150000L));
        assertThat(count.getItems()).extracting(Item::getBjdCd).containsExactly(YEOKSAM, BANGBAE, GAEPO);
        assertThat(count.getGus()).filteredOn(gu -> gu.getSggCd().equals("11680")).extracting(Gu::getCount).containsExactly(6L);
        assertThat(one.getItems()).hasSize(1);
        assertThat(one.getTotalCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("예산으로 동 찾기 : 성공 - 월세는 보증금·월세 상한 모두 만족, 중위값은 월세")
    void getRecommendations_success_wolse() {
        // when
        BudgetRecommendationResponseDto result = budgetService.getRecommendations(filter("wolse"),
                budget(null, 3000L, 100L, null, null));

        // then
        assertThat(result.getItems()).extracting(Item::getBjdCd, Item::getCount, Item::getMedian)
                .containsExactly(tuple(YEOKSAM, 4L, 75L), tuple(BANGBAE, 1L, 95L), tuple(GAEPO, 1L, 90L));
    }

    @Test
    @DisplayName("예산으로 동 찾기 : 실패 - 거래 유형 누락, 필수 상한 누락, 잘못된 정렬·limit·음수 상한")
    void getRecommendations_fail() {
        assertError(filter(null), budget(100000L, null, null, null, null), ErrorCode.INVALID_PARAMETER);
        assertError(filter("sale"), budget(null, 3000L, null, null, null), ErrorCode.BUDGET_LIMIT_REQUIRED);
        assertError(filter("jeonse"), budget(100000L, null, null, null, null), ErrorCode.BUDGET_LIMIT_REQUIRED);
        assertError(filter("wolse"), budget(null, 3000L, null, null, null), ErrorCode.BUDGET_LIMIT_REQUIRED);
        assertError(filter("sale"), budget(100000L, null, null, "high", null), ErrorCode.INVALID_PARAMETER);
        assertError(filter("sale"), budget(100000L, null, null, null, 101), ErrorCode.INVALID_PARAMETER);
        assertError(filter("sale"), budget(-1L, null, null, null, null), ErrorCode.INVALID_PARAMETER);
    }

    private void assertError(FilterRequestDto filter, BudgetSearchRequestDto budget, ErrorCode errorCode) {
        assertThatThrownBy(() -> budgetService.getRecommendations(filter, budget))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(errorCode);
    }

    private static FilterRequestDto filter(String deal) {
        return new FilterRequestDto(null, null, null, null, deal, null);
    }

    private static BudgetSearchRequestDto budget(Long maxPrice, Long maxDeposit, Long maxRent, String sort, Integer limit) {
        return new BudgetSearchRequestDto(maxPrice, maxDeposit, maxRent, sort, limit);
    }
}
