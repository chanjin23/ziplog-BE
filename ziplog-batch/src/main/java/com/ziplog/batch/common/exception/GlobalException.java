package com.ziplog.batch.common.exception;

import lombok.Getter;

/**
 * batch 모듈의 유일한 예외. 종류는 {@link ErrorCode} 로 구분하고, 상세 내용은 detail 로 덧붙인다
 */
@Getter
public class GlobalException extends RuntimeException {

    private final ErrorCode errorCode;

    public GlobalException(ErrorCode errorCode) {
        super(errorCode.getCode() + " " + errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public GlobalException(ErrorCode errorCode, String detail) {
        super(errorCode.getCode() + " " + errorCode.getMessage() + " " + detail);
        this.errorCode = errorCode;
    }

    public GlobalException(ErrorCode errorCode, String detail, Throwable cause) {
        super(errorCode.getCode() + " " + errorCode.getMessage() + " " + detail, cause);
        this.errorCode = errorCode;
    }
}
