package com.ziplog.api.region.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.dto.DongDetailResponseDto;
import com.ziplog.api.region.dto.DongSearchResponseDto;
import com.ziplog.api.region.dto.GuListResponseDto;
import com.ziplog.api.region.service.RegionService;
import com.ziplog.api.stat.dto.DealCards;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto.JeonseCost;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto.WolseCost;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.dto.Stat;
import com.ziplog.api.stat.dto.TrendCard;
import com.ziplog.api.stat.dto.TrendPoint;
import com.ziplog.api.stat.dto.WolseBandStat;
import com.ziplog.api.stat.dto.WolseCard;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(RegionController.class)
class RegionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RegionService regionService;

    @Test
    @DisplayName("동 이름 검색 : 성공 - limit 기본값 8")
    void searchDongs_success() throws Exception {
        // given
        given(regionService.searchDongs("역삼", 8)).willReturn(List.of(
                new DongSearchResponseDto("11680", "강남구", "1168010100", "역삼동", 1843L)));

        // when, then
        mockMvc.perform(get("/api/regions/search").param("q", "역삼"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sggCd").value("11680"))
                .andExpect(jsonPath("$[0].guName").value("강남구"))
                .andExpect(jsonPath("$[0].bjdCd").value("1168010100"))
                .andExpect(jsonPath("$[0].dongName").value("역삼동"))
                .andExpect(jsonPath("$[0].tradeCount").value(1843));
    }

    @Test
    @DisplayName("동 이름 검색 : 실패 - 검색어 누락")
    void searchDongs_fail_missingQ() throws Exception {
        // when, then
        mockMvc.perform(get("/api/regions/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("COMMON-001"));
    }

    @Test
    @DisplayName("동 이름 검색 : 실패 - limit 이 숫자가 아님")
    void searchDongs_fail_limitNotNumber() throws Exception {
        // when, then
        mockMvc.perform(get("/api/regions/search").param("q", "역삼").param("limit", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON-001"));
    }

    @Test
    @DisplayName("동 이름 검색 : 실패 - limit 범위 밖")
    void searchDongs_fail_limitOutOfRange() throws Exception {
        // given
        given(regionService.searchDongs("역삼", 21)).willThrow(new GlobalException(ErrorCode.INVALID_PARAMETER));

        // when, then
        mockMvc.perform(get("/api/regions/search").param("q", "역삼").param("limit", "21"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("COMMON-001"))
                .andExpect(jsonPath("$.message").value("잘못된 요청 파라미터입니다."));
    }

    @Test
    @DisplayName("구별 지표 목록 조회 : 성공 - 필터 쿼리 바인딩, 코드값 소문자, Stat 펼침")
    void getGus_success() throws Exception {
        // given
        Period period = new Period(6, YearMonth.of(2026, 6), YearMonth.of(2026, 11));
        given(regionService.getGus(any())).willReturn(new GuListResponseDto(period, DealType.WOLSE, DepositBand.D2,
                List.of(new GuListResponseDto.Item("11680", "강남구", new Stat(90L, 3, true)))));

        // when, then
        mockMvc.perform(get("/api/regions/gus")
                        .param("house", "villa,apt").param("size", "r2").param("period", "6")
                        .param("renew", "1").param("deal", "wolse").param("dep", "d2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period.months").value(6))
                .andExpect(jsonPath("$.period.from").value("2026-06"))
                .andExpect(jsonPath("$.deal").value("wolse"))
                .andExpect(jsonPath("$.dep").value("d2"))
                .andExpect(jsonPath("$.items[0].name").value("강남구"))
                .andExpect(jsonPath("$.items[0].median").value(90))
                .andExpect(jsonPath("$.items[0].count").value(3))
                .andExpect(jsonPath("$.items[0].sampleShortage").value(true))
                .andExpect(jsonPath("$.items[0].stat").doesNotExist());

        ArgumentCaptor<FilterRequestDto> captor = ArgumentCaptor.forClass(FilterRequestDto.class);
        then(regionService).should().getGus(captor.capture());
        assertThat(captor.getValue()).extracting(FilterRequestDto::getHouse, FilterRequestDto::getSize,
                        FilterRequestDto::getPeriod, FilterRequestDto::getRenew, FilterRequestDto::getDeal,
                        FilterRequestDto::getDep)
                .containsExactly("villa,apt", "r2", "6", "1", "wolse", "d2");
    }

    @Test
    @DisplayName("동 상세 조회 : 성공 - 카드 3개가 최상위에 펼쳐진다")
    void getDong_success() throws Exception {
        // given
        Period period = new Period(12, YearMonth.of(2025, 12), YearMonth.of(2026, 11));
        List<TrendPoint> trend = List.of(new TrendPoint(YearMonth.of(2026, 11), 100000L, 1, true));
        DealCards cards = new DealCards(
                new TrendCard(new Stat(95000L, 4, true), trend),
                new TrendCard(new Stat(null, 0, true), List.of()),
                new WolseCard(List.of(new WolseBandStat(DepositBand.D1, new Stat(70L, 3, true))), DepositBand.D1,
                        List.of()));
        given(regionService.getDong(eq("1168010100"), any())).willReturn(DongDetailResponseDto.builder()
                .bjdCd("1168010100").name("역삼동").sggCd("11680").guName("강남구")
                .buildingCount(2).tradeCount24m(14).period(period).cards(cards).build());

        // when, then
        mockMvc.perform(get("/api/regions/dongs/1168010100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("역삼동"))
                .andExpect(jsonPath("$.cards").doesNotExist())
                .andExpect(jsonPath("$.sale.median").value(95000))
                .andExpect(jsonPath("$.sale.trend[0].ym").value("2026-11"))
                .andExpect(jsonPath("$.sale.trend[0].reporting").value(true))
                .andExpect(jsonPath("$.jeonse.median").isEmpty())
                .andExpect(jsonPath("$.wolse.bands[0].dep").value("d1"))
                .andExpect(jsonPath("$.wolse.bands[0].median").value(70))
                .andExpect(jsonPath("$.wolse.trendDep").value("d1"));
    }

    @Test
    @DisplayName("동별 지표 목록 조회 : 실패 - minCount 가 숫자가 아님")
    void getDongs_fail_minCountNotNumber() throws Exception {
        // when, then
        mockMvc.perform(get("/api/regions/dongs").param("minCount", "many"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON-001"));
    }

    @Test
    @DisplayName("동 월 부담액 추정 조회 : 성공 - rate 없으면 null 로 넘기고 dep 는 필터로")
    void getDongMonthlyCosts_success() throws Exception {
        // given
        given(regionService.getDongMonthlyCosts(eq("1168010100"), eq(null), any()))
                .willReturn(new MonthlyCostResponseDto(new BigDecimal("4.0"), new JeonseCost(137L, 388),
                        new WolseCost(DepositBand.D2, 79L, 96)));

        // when, then
        mockMvc.perform(get("/api/regions/dongs/1168010100/monthly-costs").param("dep", "d2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rate").value(4.0))
                .andExpect(jsonPath("$.wolse.dep").value("d2"));

        ArgumentCaptor<FilterRequestDto> captor = ArgumentCaptor.forClass(FilterRequestDto.class);
        then(regionService).should().getDongMonthlyCosts(eq("1168010100"), eq(null), captor.capture());
        assertThat(captor.getValue().getDep()).isEqualTo("d2");
    }
}
