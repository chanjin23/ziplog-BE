package com.ziplog.api.common.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 화면 설정값 바인딩과 기준 시계 (KST). 기준일·기간 계산은 이 Clock 으로 한다 (SDD-004 §5.1)
 */
@Configuration
@EnableConfigurationProperties(SettingProperties.class)
public class SettingConfig {

    public static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        return Clock.system(KST);
    }
}
