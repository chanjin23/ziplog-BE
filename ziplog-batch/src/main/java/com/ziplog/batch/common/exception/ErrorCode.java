package com.ziplog.batch.common.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * batch 모듈 오류 코드. 형식 {DOMAIN}-{3자리}. 수집 요청 코드는 docs/API.md §9 와 같다
 */
@Getter
@AllArgsConstructor
public enum ErrorCode {

    INVALID_PARAMETER(HttpStatus.BAD_REQUEST, "COMMON-001", "잘못된 요청 파라미터입니다."),

    COLLECT_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "COLLECT-001", "해당 수집 요청을 찾을 수 없습니다."),
    COLLECT_UNIT_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "COLLECT-002", "한 번에 요청할 수 있는 수집 범위를 넘었습니다."),
    COLLECT_REQUEST_OVERLAPPED(HttpStatus.CONFLICT, "COLLECT-003", "이미 진행 중인 수집 요청과 범위가 겹칩니다."),
    // batch 내부 전용 (HTTP 응답에 쓰지 않는다, SDD-003 D23)
    COLLECT_CORE_LOAD_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "COLLECT-004", "core 반영에 실패한 수집 단위가 있습니다."),

    MOLIT_API_CALL_FAILED(HttpStatus.BAD_GATEWAY, "MOLIT-001", "실거래가 API 호출에 실패했습니다."),
    MOLIT_API_RESULT_ERROR(HttpStatus.BAD_GATEWAY, "MOLIT-002", "실거래가 API 가 오류 결과를 돌려줬습니다."),
    MOLIT_API_QUOTA_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "MOLIT-003", "실거래가 API 일일 호출 한도를 넘었습니다."),
    MOLIT_API_KEY_MISSING(HttpStatus.INTERNAL_SERVER_ERROR, "MOLIT-004", "실거래가 API 인증키가 설정되지 않았습니다."),
    MOLIT_API_PARSE_FAILED(HttpStatus.BAD_GATEWAY, "MOLIT-005", "실거래가 API 응답을 해석할 수 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
