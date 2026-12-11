package com.ziplog.batch.collect.scheduler;

import com.ziplog.batch.collect.service.CollectRequestService;
import com.ziplog.batch.common.config.CollectProperties;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 정기 수집 (D5): 요청 테이블에 SCHEDULED 요청을 등록만 한다. 실행은 폴링이 한다
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("ziplog.collect.worker-enabled")
public class CollectScheduler {

    private final CollectRequestService collectRequestService;
    private final CollectProperties properties;

    @Scheduled(cron = "${ziplog.collect.daily-cron}", zone = "${ziplog.collect.zone}")
    public void registerDaily() {
        try {
            collectRequestService.registerScheduled(LocalDate.now(properties.zone()));
        } catch (RuntimeException e) {
            log.error("정기 수집 요청 등록 실패", e);
        }
    }
}
