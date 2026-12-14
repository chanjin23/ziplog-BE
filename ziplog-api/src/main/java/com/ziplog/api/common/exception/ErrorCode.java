package com.ziplog.api.common.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 화면·설정 API 오류 코드 (API.md §7). 형식 {DOMAIN}-{3자리}
 */
@Getter
@AllArgsConstructor
public enum ErrorCode {

    INVALID_PARAMETER(HttpStatus.BAD_REQUEST, "COMMON-001", "잘못된 요청 파라미터입니다."),

    REGION_NOT_FOUND_BY_SGG_CD(HttpStatus.NOT_FOUND, "REGION-001", "해당 구를 찾을 수 없습니다."),
    DONG_NOT_FOUND_BY_BJD_CD(HttpStatus.NOT_FOUND, "REGION-002", "해당 동을 찾을 수 없습니다."),

    BUILDING_NOT_FOUND_BY_ID(HttpStatus.NOT_FOUND, "BUILDING-001", "해당 건물을 찾을 수 없습니다."),

    BUDGET_LIMIT_REQUIRED(HttpStatus.BAD_REQUEST, "BUDGET-001", "거래 유형에 맞는 예산을 입력해 주세요.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
