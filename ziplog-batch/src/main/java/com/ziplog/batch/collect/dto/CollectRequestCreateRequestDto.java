package com.ziplog.batch.collect.dto;

import java.time.YearMonth;
import java.util.List;

/**
 * 수집 요청 등록 입력. sggCds 가 비어 있으면 수집 대상 구 전체
 */
public record CollectRequestCreateRequestDto(
        String source,                  // MANUAL / SCHEDULED
        List<String> dataTypes,         // api_type 코드
        List<String> sggCds,
        YearMonth fromYm,
        YearMonth toYm,
        String reason) {
}
