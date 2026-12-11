package com.ziplog.batch.collect.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withTooManyRequests;

import com.ziplog.batch.common.config.CollectProperties;
import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import com.ziplog.batch.support.MolitFixtures;
import java.time.Duration;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class MolitApiClientTest {

    // Encoding 키 모양 (% 포함). 다시 인코딩되면 %25 가 된다
    private static final String SERVICE_KEY = "abc%2Bdef%2Fg%3D%3D";
    private static final String URL = "https://apis.data.go.kr/1613000/RTMSDataSvcRHTrade2/getRTMSDataSvcRHTrade2"
            + "?serviceKey=" + SERVICE_KEY + "&LAWD_CD=11680&DEAL_YMD=202410&pageNo=1&numOfRows=1000";

    private MockRestServiceServer server;
    private MolitApiClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        CollectProperties properties = new CollectProperties(false, "https://apis.data.go.kr/1613000", 1000,
                ZoneId.of("Asia/Seoul"), 3, 12, 1000,
                new CollectProperties.Retry(3, Duration.ofMillis(1)),
                new CollectProperties.Timeout(Duration.ofSeconds(5), Duration.ofSeconds(30)));
        MockEnvironment environment = new MockEnvironment()
                .withProperty("DATA_GO_KR_RH_TRADE_SERVICE_KEY", SERVICE_KEY);
        client = new MolitApiClient(builder.build(), new MolitXmlParser(), properties, environment);
    }

    @Test
    @DisplayName("페이지 호출 (인증키 재인코딩 없음) : 성공")
    void fetchPage_success() {
        // given
        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess(MolitFixtures.load("rh_trade"), MediaType.APPLICATION_XML));

        // when
        MolitPage page = client.fetchPage(MolitApiType.RH_TRADE, "11680", "202410", 1);

        // then
        assertThat(page.items()).hasSize(2);
        server.verify();
    }

    @Test
    @DisplayName("5xx 두 번 뒤 재시도 : 성공")
    void fetchPage_success_afterRetry() {
        // given
        server.expect(times(2), requestTo(URL)).andRespond(withServerError());
        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess(MolitFixtures.load("rh_trade"), MediaType.APPLICATION_XML));

        // when
        MolitPage page = client.fetchPage(MolitApiType.RH_TRADE, "11680", "202410", 1);

        // then
        assertThat(page.isSuccess()).isTrue();
        server.verify();
    }

    @Test
    @DisplayName("재시도 3회 모두 실패 : 실패")
    void fetchPage_fail_retryExhausted() {
        // given: 첫 호출 + 재시도 3회
        server.expect(times(4), requestTo(URL)).andRespond(withServerError());

        // when // then
        assertThatThrownBy(() -> client.fetchPage(MolitApiType.RH_TRADE, "11680", "202410", 1))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.MOLIT_API_CALL_FAILED);
        server.verify();
    }

    @Test
    @DisplayName("HTTP 429 : 한도 초과로 실패")
    void fetchPage_fail_http429() {
        // given
        server.expect(once(), requestTo(URL)).andRespond(withTooManyRequests());

        // when // then
        assertThatThrownBy(() -> client.fetchPage(MolitApiType.RH_TRADE, "11680", "202410", 1))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.MOLIT_API_QUOTA_EXCEEDED);
    }

    @Test
    @DisplayName("게이트웨이 코드 22 : 한도 초과로 실패")
    void fetchPage_fail_gatewayQuota() {
        // given
        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess(MolitFixtures.load("quota_exceeded"), MediaType.TEXT_XML));

        // when // then
        assertThatThrownBy(() -> client.fetchPage(MolitApiType.RH_TRADE, "11680", "202410", 1))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.MOLIT_API_QUOTA_EXCEEDED);
    }

    @Test
    @DisplayName("인증키 없음 : 호출 없이 실패")
    void fetchPage_fail_missingKey() {
        // when // then
        assertThatThrownBy(() -> client.fetchPage(MolitApiType.OFFI_RENT, "11680", "202410", 1))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.MOLIT_API_KEY_MISSING);
        server.verify();
    }
}
