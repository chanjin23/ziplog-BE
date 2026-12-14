package com.ziplog.api.meta.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.common.dto.CodeLabelDto;
import com.ziplog.api.meta.dto.MetaResponseDto;
import com.ziplog.api.meta.service.MetaService;
import com.ziplog.api.support.TestSettings;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MetaController.class)
class MetaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MetaService metaService;

    @Test
    @DisplayName("설정값·기준일 조회 : 성공 - 코드값은 소문자, 날짜·월은 문자열")
    void getMeta_success() throws Exception {
        // given
        SettingProperties settings = TestSettings.settings();
        given(metaService.getMeta()).willReturn(MetaResponseDto.builder()
                .dataDate(LocalDate.of(2026, 12, 1))
                .periodEndYm(YearMonth.of(2026, 11))
                .trendMonths(24)
                .houseTypes(Arrays.stream(HouseType.values()).map(CodeLabelDto::of).toList())
                .dealTypes(Arrays.stream(DealType.values()).map(CodeLabelDto::of).toList())
                .sizeBands(settings.sizeBands())
                .depositBands(settings.depositBands())
                .jeonseRatio(settings.jeonseRatio())
                .defaultRate(settings.defaultRate())
                .minSample(settings.minSample())
                .minSampleBuilding(settings.minSampleBuilding())
                .budgetDefaults(settings.budgetDefaults())
                .build());

        // when, then
        mockMvc.perform(get("/api/meta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataDate").value("2026-12-01"))
                .andExpect(jsonPath("$.periodEndYm").value("2026-11"))
                .andExpect(jsonPath("$.houseTypes[1].code").value("villa"))
                .andExpect(jsonPath("$.houseTypes[1].label").value("빌라"))
                .andExpect(jsonPath("$.dealTypes[0].code").value("sale"))
                .andExpect(jsonPath("$.sizeBands[1].code").value("r15"))
                .andExpect(jsonPath("$.sizeBands[0].minArea").isEmpty())
                .andExpect(jsonPath("$.sizeBands[0].maxArea").value(26))
                .andExpect(jsonPath("$.depositBands[2].code").value("d3"))
                .andExpect(jsonPath("$.depositBands[2].min").value(5000))
                .andExpect(jsonPath("$.jeonseRatio.caution").value(0.7))
                .andExpect(jsonPath("$.budgetDefaults.maxRent").value(60));
    }
}
