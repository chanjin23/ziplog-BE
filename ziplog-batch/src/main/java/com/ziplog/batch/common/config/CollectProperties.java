package com.ziplog.batch.common.config;

import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 수집 설정 (SDD-003 §8). application.yaml 의 ziplog.collect
 */
@ConfigurationProperties("ziplog.collect")
public record CollectProperties(
        boolean workerEnabled,          // 상주 모드: 기동 정리·폴링·정기 수집 (수동 등록 모드에서는 false)
        String baseUrl,                 // https://apis.data.go.kr/1613000
        int numOfRows,                  // 페이지당 행 수 (1000)
        ZoneId zone,                    // 이번 달·cron 기준 시간대
        int dailyMonths,                // 매일 정기 수집 개월 수 (이번 달 포함)
        int monthlyMonths,              // 매월 1일 정기 수집 개월 수
        int maxUnitsPerRequest,         // 수동 요청 단위 수 한도
        Retry retry,
        Timeout timeout) {

    public record Retry(
            int maxRetries,             // 첫 호출 뒤 재시도 횟수
            Duration initialBackoff) {  // 첫 재시도 대기, 이후 2배씩
    }

    public record Timeout(
            Duration connect,
            Duration read) {
    }
}
