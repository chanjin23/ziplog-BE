package com.ziplog.api.common.exception;

import lombok.Getter;

/**
 * api 모듈의 유일한 예외. 종류는 ErrorCode 로 구분한다 (컨벤션 §9)
 */
@Getter
public class GlobalException extends RuntimeException {

    private final ErrorCode errorCode;

    public GlobalException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }
}
