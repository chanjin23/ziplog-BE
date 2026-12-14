package com.ziplog.api.building.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ziplog.api.building.dto.BuildingDetailResponseDto;
import com.ziplog.api.building.dto.BuildingListResponseDto;
import com.ziplog.api.building.dto.BuildingTradeResponseDto;
import com.ziplog.api.building.service.BuildingService;
import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.JeonseRatioLevel;
import com.ziplog.api.common.code.RatioBasis;
import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.dto.PageRequestDto;
import com.ziplog.api.common.dto.PageResponse;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.stat.dto.DealCards;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto.JeonseCost;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto.WolseCost;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.dto.Stat;
import com.ziplog.api.stat.dto.TrendCard;
import com.ziplog.api.stat.dto.WolseBandStat;
import com.ziplog.api.stat.dto.WolseCard;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BuildingController.class)
class BuildingControllerTest {

    private static final JeonseRatio RATIO = JeonseRatio.builder()
            .houseType(HouseType.VILLA).size(SizeBand.R2).ratio(new BigDecimal("0.81")).level(JeonseRatioLevel.HIGH)
            .basis(RatioBasis.DONG).saleCount(14).jeonseCount(37).sampleShortage(false).build();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BuildingService buildingService;

    @Test
    @DisplayName("건물 목록 조회 : 성공 - 필터·정렬·페이징 바인딩, 월세 dep 와 중위값을 한 객체로")
    void getBuildings_success() throws Exception {
        // given
        BuildingListResponseDto item = BuildingListResponseDto.builder()
                .buildingId(10231L).name("역삼그린빌").houseType(HouseType.VILLA).jibun("736-12")
                .sale(new Stat(52000L, 2, true)).jeonse(new Stat(31000L, 7, false))
                .wolse(new WolseBandStat(DepositBand.D1, new Stat(72L, 5, false)))
                .jeonseRatio(RATIO)
                .build();
        given(buildingService.getBuildings(eq("1168010100"), eq("name"), any(), any()))
                .willReturn(PageResponse.of(List.of(item), 1, 10, 11));

        // when, then
        mockMvc.perform(get("/api/buildings")
                        .param("bjdCd", "1168010100").param("sort", "name").param("house", "villa").param("dep", "d1")
                        .param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].buildingId").value(10231))
                .andExpect(jsonPath("$.content[0].houseType").value("villa"))
                .andExpect(jsonPath("$.content[0].sale.median").value(52000))
                .andExpect(jsonPath("$.content[0].wolse.dep").value("d1"))
                .andExpect(jsonPath("$.content[0].wolse.median").value(72))
                .andExpect(jsonPath("$.content[0].jeonseRatio.size").value("r2"))
                .andExpect(jsonPath("$.content[0].jeonseRatio.ratio").value(0.81))
                .andExpect(jsonPath("$.content[0].jeonseRatio.level").value("high"))
                .andExpect(jsonPath("$.content[0].jeonseRatio.basis").value("dong"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(11))
                .andExpect(jsonPath("$.hasNext").value(false));

        ArgumentCaptor<FilterRequestDto> filter = ArgumentCaptor.forClass(FilterRequestDto.class);
        ArgumentCaptor<PageRequestDto> page = ArgumentCaptor.forClass(PageRequestDto.class);
        then(buildingService).should().getBuildings(eq("1168010100"), eq("name"), filter.capture(), page.capture());
        assertThat(filter.getValue()).extracting(FilterRequestDto::getHouse, FilterRequestDto::getDep)
                .containsExactly("villa", "d1");
        assertThat(page.getValue()).extracting(PageRequestDto::getPage, PageRequestDto::getPageSize)
                .containsExactly(1, 10);
    }

    @Test
    @DisplayName("건물 목록 조회 : 실패 - bjdCd 누락")
    void getBuildings_fail_missingBjdCd() throws Exception {
        // when, then
        mockMvc.perform(get("/api/buildings"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON-001"));
    }

    @Test
    @DisplayName("건물 목록 조회 : 실패 - page 가 숫자가 아님")
    void getBuildings_fail_pageNotNumber() throws Exception {
        // when, then
        mockMvc.perform(get("/api/buildings").param("bjdCd", "1168010100").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("COMMON-001"));
    }

    @Test
    @DisplayName("건물 상세 조회 : 성공 - 카드는 펼치고 면적·전세가율을 함께")
    void getBuilding_success() throws Exception {
        // given
        Stat stat = new Stat(52000L, 2, true);
        BuildingDetailResponseDto detail = BuildingDetailResponseDto.builder()
                .buildingId(10231L).name("역삼그린빌").houseType(HouseType.VILLA)
                .sggCd("11680").guName("강남구").bjdCd("1168010100").dongName("역삼동").jibun("736-12")
                .tradeCount24m(41)
                .areas(List.of(new BigDecimal("29.60"), new BigDecimal("38.50")))
                .period(new Period(12, YearMonth.of(2025, 12), YearMonth.of(2026, 11)))
                .cards(new DealCards(new TrendCard(stat, List.of()), new TrendCard(stat, List.of()),
                        new WolseCard(List.of(), DepositBand.D1, List.of())))
                .jeonseRatio(RATIO)
                .build();
        given(buildingService.getBuilding(eq(10231L), any())).willReturn(detail);

        // when, then
        mockMvc.perform(get("/api/buildings/10231").param("size", "r2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dongName").value("역삼동"))
                .andExpect(jsonPath("$.areas[0]").value(29.6))
                .andExpect(jsonPath("$.period.from").value("2025-12"))
                .andExpect(jsonPath("$.sale.median").value(52000))
                .andExpect(jsonPath("$.wolse.trendDep").value("d1"))
                .andExpect(jsonPath("$.cards").doesNotExist())
                .andExpect(jsonPath("$.jeonseRatio.houseType").value("villa"));
    }

    @Test
    @DisplayName("건물 상세 조회 : 실패 - 없는 건물")
    void getBuilding_fail_notFound() throws Exception {
        // given
        given(buildingService.getBuilding(eq(1L), any())).willThrow(new GlobalException(ErrorCode.BUILDING_NOT_FOUND_BY_ID));

        // when, then
        mockMvc.perform(get("/api/buildings/1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BUILDING-001"));
    }

    @Test
    @DisplayName("건물 거래 내역 조회 : 성공 - type 바인딩, 날짜·코드값 표현")
    void getTrades_success() throws Exception {
        // given
        BuildingTradeResponseDto trade = BuildingTradeResponseDto.builder()
                .dealDate(LocalDate.of(2026, 10, 12)).dealType(DealType.WOLSE).floor(3).area(new BigDecimal("33.12"))
                .deposit(1000L).monthlyRent(55L).contractType(ContractType.NEW).reporting(true)
                .build();
        given(buildingService.getTrades(eq(10231L), eq("wolse"), any(), any()))
                .willReturn(PageResponse.of(List.of(trade), 0, 30, 1));

        // when, then
        mockMvc.perform(get("/api/buildings/10231/trades").param("type", "wolse"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].dealDate").value("2026-10-12"))
                .andExpect(jsonPath("$.content[0].dealType").value("wolse"))
                .andExpect(jsonPath("$.content[0].area").value(33.12))
                .andExpect(jsonPath("$.content[0].price").isEmpty())
                .andExpect(jsonPath("$.content[0].contractType").value("new"))
                .andExpect(jsonPath("$.content[0].reporting").value(true));
    }

    @Test
    @DisplayName("건물 월 부담액 추정 조회 : 성공 - rate 바인딩과 응답 모양")
    void getMonthlyCosts_success() throws Exception {
        // given
        given(buildingService.getMonthlyCosts(eq(10231L), eq(new BigDecimal("3.5")), any()))
                .willReturn(new MonthlyCostResponseDto(new BigDecimal("3.5"), new JeonseCost(137L, 388),
                        new WolseCost(DepositBand.D1, 79L, 96)));

        // when, then
        mockMvc.perform(get("/api/buildings/10231/monthly-costs").param("rate", "3.5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rate").value(3.5))
                .andExpect(jsonPath("$.jeonse.median").value(137))
                .andExpect(jsonPath("$.wolse.dep").value("d1"))
                .andExpect(jsonPath("$.wolse.count").value(96));
    }

    @Test
    @DisplayName("건물 월 부담액 추정 조회 : 실패 - rate 가 숫자가 아님")
    void getMonthlyCosts_fail_rateNotNumber() throws Exception {
        // when, then
        mockMvc.perform(get("/api/buildings/10231/monthly-costs").param("rate", "high"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON-001"));
    }
}
