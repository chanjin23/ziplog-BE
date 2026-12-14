package com.ziplog.batch.collect.dto;

/**
 * 요청 하나의 raw.collect_job 상태별 건수
 */
public record CollectJobStatusCount(String status, long count) {
}
