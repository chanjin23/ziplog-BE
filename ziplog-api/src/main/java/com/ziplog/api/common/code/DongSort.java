package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import java.util.Arrays;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 서울 전체 동 목록 정렬 (4.5 sort). high·low 는 중위값, count 는 거래 수
 */
@Getter
@AllArgsConstructor
public enum DongSort {

    HIGH("high"),
    LOW("low"),
    COUNT("count");

    @JsonValue
    private final String code;

    public static DongSort fromCode(String code) {
        return Arrays.stream(values())
                .filter(sort -> sort.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
