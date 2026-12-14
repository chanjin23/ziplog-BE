package com.ziplog.batch.collect.dto;

import com.ziplog.batch.collect.client.MolitApiType;

/**
 * 종류별 평균 호출 페이지 수 (SUCCESS 단위 기준, 예상 호출 수 계산용)
 */
public record CollectAvgPages(MolitApiType apiType, double avgPages) {
}
