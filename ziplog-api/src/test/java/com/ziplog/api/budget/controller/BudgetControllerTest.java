package com.ziplog.api.budget.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto;
import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto.Gu;
import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto.Item;
import com.ziplog.api.budget.dto.BudgetSearchRequestDto;
import com.ziplog.api.budget.service.BudgetService;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.stat.dto.Period;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BudgetController.class)
class BudgetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BudgetService budgetService;

    @Test
    @DisplayName("예산으로 동 찾기 : 성공 - 예산·정렬·필터 바인딩과 응답 모양")
    void getRecommendations_success() throws Exception {
        // given
        Item item = Item.builder().rank(1).bjdCd("1121510500").dongName("화양동").sggCd("11215").guName("광진구")
                .count(214).median(52L).sampleShortage(false).mainHouseType(HouseType.VILLA).build();
        given(budgetService.getRecommendations(any(), any())).willReturn(BudgetRecommendationResponseDto.builder()
                .period(new Period(12, YearMonth.of(2025, 12), YearMonth.of(2026, 11)))
                .deal(DealType.WOLSE)
                .totalCount(132)
                .items(List.of(item))
                .gus(List.of(new Gu("11215", "광진구", 1032)))
                .build());

        // when, then
        mockMvc.perform(get("/api/budget-recommendations")
                        .param("deal", "wolse").param("maxDeposit", "3000").param("maxRent", "60")
                        .param("size", "r15").param("sort", "low").param("limit", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deal").value("wolse"))
                .andExpect(jsonPath("$.totalCount").value(132))
                .andExpect(jsonPath("$.items[0].rank").value(1))
                .andExpect(jsonPath("$.items[0].mainHouseType").value("villa"))
                .andExpect(jsonPath("$.gus[0].name").value("광진구"));

        ArgumentCaptor<FilterRequestDto> filter = ArgumentCaptor.forClass(FilterRequestDto.class);
        ArgumentCaptor<BudgetSearchRequestDto> budget = ArgumentCaptor.forClass(BudgetSearchRequestDto.class);
        then(budgetService).should().getRecommendations(filter.capture(), budget.capture());
        assertThat(filter.getValue()).extracting(FilterRequestDto::getDeal, FilterRequestDto::getSize)
                .containsExactly("wolse", "r15");
        assertThat(budget.getValue()).extracting(BudgetSearchRequestDto::getMaxPrice, BudgetSearchRequestDto::getMaxDeposit,
                        BudgetSearchRequestDto::getMaxRent, BudgetSearchRequestDto::getSort, BudgetSearchRequestDto::getLimit)
                .containsExactly(null, 3000L, 60L, "low", 20);
    }

    @Test
    @DisplayName("예산으로 동 찾기 : 실패 - 필수 상한 누락은 BUDGET-001")
    void getRecommendations_fail_limitRequired() throws Exception {
        // given
        given(budgetService.getRecommendations(any(), any())).willThrow(new GlobalException(ErrorCode.BUDGET_LIMIT_REQUIRED));

        // when, then
        mockMvc.perform(get("/api/budget-recommendations").param("deal", "sale"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUDGET-001"));
    }

    @Test
    @DisplayName("예산으로 동 찾기 : 실패 - 상한이 숫자가 아님")
    void getRecommendations_fail_notNumber() throws Exception {
        // when, then
        mockMvc.perform(get("/api/budget-recommendations").param("deal", "sale").param("maxPrice", "6억"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON-001"));
    }
}
