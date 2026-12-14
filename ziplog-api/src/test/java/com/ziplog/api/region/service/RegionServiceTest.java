package com.ziplog.api.region.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.dto.DongSearchResponseDto;
import com.ziplog.api.support.IntegrationTestSupport;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

@Sql(scripts = {"/sql/cleanup.sql", "/sql/dong-search.sql"})
@Sql(scripts = "/sql/cleanup.sql", executionPhase = AFTER_TEST_METHOD)
class RegionServiceTest extends IntegrationTestSupport {

    @Autowired
    private RegionService regionService;

    @Test
    @DisplayName("동 이름 검색 : 성공 - 24개월 거래 수 순, 해제·기간 밖 거래 제외")
    void searchDongs_success_orderByTradeCount() {
        // given
        String q = "강남구";

        // when
        List<DongSearchResponseDto> result = regionService.searchDongs(q, 2);

        // then
        assertThat(result)
                .extracting(DongSearchResponseDto::getBjdCd, DongSearchResponseDto::getDongName,
                        DongSearchResponseDto::getGuName, DongSearchResponseDto::getTradeCount)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("1168010300", "개포동", "강남구", 3L),
                        org.assertj.core.groups.Tuple.tuple("1168010100", "역삼동", "강남구", 2L));
    }

    @Test
    @DisplayName("동 이름 검색 : 성공 - \"{구} {동}\" 부분 일치")
    void searchDongs_success_guAndDong() {
        // when
        List<DongSearchResponseDto> result = regionService.searchDongs(" 강남구 역삼 ", 8);

        // then
        assertThat(result).singleElement()
                .satisfies(dong -> {
                    assertThat(dong.getSggCd()).isEqualTo("11680");
                    assertThat(dong.getBjdCd()).isEqualTo("1168010100");
                    assertThat(dong.getTradeCount()).isEqualTo(2L);
                });
    }

    @Test
    @DisplayName("동 이름 검색 : 성공 - 공백 검색어는 빈 배열")
    void searchDongs_success_blank() {
        // when
        List<DongSearchResponseDto> result = regionService.searchDongs("  ", 8);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("동 이름 검색 : 실패 - limit 범위 밖")
    void searchDongs_fail_limitOutOfRange() {
        // when, then
        assertThatThrownBy(() -> regionService.searchDongs("역삼", 21))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
    }
}
