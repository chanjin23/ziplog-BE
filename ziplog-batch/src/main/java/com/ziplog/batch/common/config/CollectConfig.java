package com.ziplog.batch.common.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * 수집 설정 바인딩과 국토교통부 API 용 RestClient (타임아웃 SDD-003 §6)
 */
@Configuration
@EnableConfigurationProperties(CollectProperties.class)
public class CollectConfig {

    @Bean
    public RestClient molitRestClient(RestClient.Builder builder, CollectProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.timeout().connect());
        requestFactory.setReadTimeout(properties.timeout().read());
        return builder.requestFactory(requestFactory).build();
    }
}
