package com.ziplog.batch.common.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 상주 모드에서만 스케줄러(폴링·정기 수집)를 켠다. 수동 등록 모드·테스트에서는 꺼진다 (SDD-003 D7)
 */
@Configuration
@EnableScheduling
@ConditionalOnBooleanProperty("ziplog.collect.worker-enabled")
public class SchedulingConfig {
}
