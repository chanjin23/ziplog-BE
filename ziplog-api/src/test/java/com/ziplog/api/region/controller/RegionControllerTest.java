package com.ziplog.api.region.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.dto.DongSearchResponseDto;
import com.ziplog.api.region.service.RegionService;
import java.util.List;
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
}
