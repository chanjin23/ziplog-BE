package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 전세가율 계산 단위 (API.md §3.5 basis, PRD F4-2). 건물 표본이 부족하면 동 × 유형 × 크기로 대신한다
 */
@Getter
@AllArgsConstructor
public enum RatioBasis implements ApiCode {

    BUILDING("building", "건물 기준"),
    DONG("dong", "동 평균 기준");

    @JsonValue
    private final String code;     // API 코드 (응답)
    private final String label;    // 한글 라벨 (/api/meta 로만 노출)
}
