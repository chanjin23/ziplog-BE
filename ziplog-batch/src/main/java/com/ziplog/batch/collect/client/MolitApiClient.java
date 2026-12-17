package com.ziplog.batch.collect.client;

import com.ziplog.batch.common.config.CollectProperties;
import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import java.net.URI;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 국토교통부 API 한 페이지 호출 (SDD-003 §6).
 * 타임아웃·연결 오류·5xx 는 백오프 재시도, 한도 초과(429, 코드 22)는 MOLIT-003 으로 던진다.
 * 인증키가 들어간 URI 는 로그에 남기지 않는다
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MolitApiClient {

    private final RestClient molitRestClient;
    private final MolitXmlParser molitXmlParser;
    private final CollectProperties properties;
    private final Environment environment;

    public MolitPage fetchPage(MolitApiType type, String lawdCd, String dealYm, int pageNo) {
        URI uri = buildUri(type, lawdCd, dealYm, pageNo);
        int maxRetries = properties.retry().maxRetries();
        // 성공하거나 재시도할 수 없는 오류가 날 때까지 반복
        for (int attempt = 0; ; attempt++) {
            try {
                MolitPage page = molitXmlParser.parse(call(uri));
                // 한도 초과는 HTTP 200 + resultCode 22 로도 온다
                if (page.isQuotaExceeded()) {
                    throw new GlobalException(ErrorCode.MOLIT_API_QUOTA_EXCEEDED, page.resultMsg());
                }
                return page;   // resultCode 가 다른 오류면 호출한 쪽이 판단한다
            } catch (HttpClientErrorException e) {
                // 4xx 는 다시 불러도 같으니 재시도하지 않는다
                if (e.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)) {
                    throw new GlobalException(ErrorCode.MOLIT_API_QUOTA_EXCEEDED, "HTTP 429", e);
                }
                throw new GlobalException(ErrorCode.MOLIT_API_CALL_FAILED, "HTTP " + e.getStatusCode().value(), e);
            } catch (ResourceAccessException | HttpServerErrorException e) {
                // 타임아웃·연결 오류·5xx 는 일시적일 수 있어 지수 백오프로 재시도 (1s → 2s → 4s)
                if (attempt >= maxRetries) {
                    throw new GlobalException(ErrorCode.MOLIT_API_CALL_FAILED,
                            "재시도 " + maxRetries + "회 후 실패: " + e.getMessage(), e);
                }
                Duration backoff = properties.retry().initialBackoff().multipliedBy(1L << attempt);
                log.warn("[{} {} {}] {}페이지 호출 실패, {}ms 후 재시도 ({}/{}): {}", type, lawdCd, dealYm, pageNo,
                        backoff.toMillis(), attempt + 1, maxRetries, e.getMessage());
                sleep(backoff);
            }
        }
    }

    private byte[] call(URI uri) {
        return molitRestClient.get()
                .uri(uri)
                .retrieve()
                .body(byte[].class);
    }

    // Encoding 키를 다시 인코딩하지 않도록 build(true) (컨벤션 §12)
    private URI buildUri(MolitApiType type, String lawdCd, String dealYm, int pageNo) {
        String serviceKey = environment.getProperty(type.getServiceKeyProperty());
        if (!StringUtils.hasText(serviceKey)) {
            throw new GlobalException(ErrorCode.MOLIT_API_KEY_MISSING, type.getServiceKeyProperty());
        }
        return UriComponentsBuilder.fromUriString(properties.baseUrl() + type.getPath())
                .queryParam("serviceKey", serviceKey.trim())
                .queryParam("LAWD_CD", lawdCd)
                .queryParam("DEAL_YMD", dealYm)
                .queryParam("pageNo", pageNo)
                .queryParam("numOfRows", properties.numOfRows())
                .build(true)
                .toUri();
    }

    private void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GlobalException(ErrorCode.MOLIT_API_CALL_FAILED, "재시도 대기 중 중단", e);
        }
    }
}
