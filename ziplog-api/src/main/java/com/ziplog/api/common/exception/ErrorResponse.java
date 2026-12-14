package com.ziplog.api.common.exception;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 실패 응답 본문 {"success": false, "code": "…", "message": "…"} (API.md §2.4)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {

    private boolean success;        // 항상 false
    private String code;            // 오류 코드 (REGION-002)
    private String message;         // 한글 메시지

    public static ErrorResponse of(ErrorCode errorCode) {
        return new ErrorResponse(false, errorCode.getCode(), errorCode.getMessage());
    }
}
