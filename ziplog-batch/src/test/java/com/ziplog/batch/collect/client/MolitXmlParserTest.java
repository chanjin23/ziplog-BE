package com.ziplog.batch.collect.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import com.ziplog.batch.support.MolitFixtures;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MolitXmlParserTest {

    private final MolitXmlParser parser = new MolitXmlParser();

    @ParameterizedTest
    @EnumSource(MolitApiType.class)
    @DisplayName("6종 응답 파싱 : 성공")
    void parse_success_allTypes(MolitApiType type) {
        // given
        byte[] body = MolitFixtures.load(type.name().toLowerCase());

        // when
        MolitPage page = parser.parse(body);

        // then
        assertThat(page.isSuccess()).isTrue();
        assertThat(page.totalCount()).isEqualTo(2);
        assertThat(page.items()).hasSize(2);
        assertThat(page.items().getFirst().keySet()).containsAll(type.getFields());
    }

    @Test
    @DisplayName("빈 값 공백 한 칸·콤마 금액 원문 유지 : 성공")
    void parse_success_keepsRawText() {
        // given
        byte[] body = MolitFixtures.load("rh_trade");

        // when
        Map<String, String> item = parser.parse(body).items().getFirst();

        // then
        assertThat(item.get("cdealType")).isEqualTo(" ");
        assertThat(item.get("dealAmount")).isEqualTo("36,000");
        assertThat(item.get("mhouseNm")).isEqualTo("삼우파크");
    }

    @Test
    @DisplayName("거래 없는 달 : 성공 (0건)")
    void parse_success_empty() {
        // when
        MolitPage page = parser.parse(MolitFixtures.load("empty"));

        // then
        assertThat(page.isSuccess()).isTrue();
        assertThat(page.totalCount()).isZero();
        assertThat(page.items()).isEmpty();
    }

    @Test
    @DisplayName("게이트웨이 한도 초과 응답 : 코드 22 로 해석")
    void parse_success_quotaExceeded() {
        // when
        MolitPage page = parser.parse(MolitFixtures.load("quota_exceeded"));

        // then
        assertThat(page.isQuotaExceeded()).isTrue();
        assertThat(page.totalCount()).isNull();
        assertThat(page.resultMsg()).isEqualTo("LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR");
    }

    @Test
    @DisplayName("XML 이 아닌 응답 : 실패")
    void parse_fail_notXml() {
        // given
        byte[] body = "Unexpected errors".getBytes(StandardCharsets.UTF_8);

        // when // then
        assertThatThrownBy(() -> parser.parse(body))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.MOLIT_API_PARSE_FAILED);
    }
}
