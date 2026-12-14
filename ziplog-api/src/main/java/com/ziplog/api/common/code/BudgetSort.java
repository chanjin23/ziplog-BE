package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import java.util.Arrays;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 예산 추천 정렬 (4.12 sort). count 는 예산 안 거래 많은 순 (PRD P8), low 는 중위값 낮은 순
 */
@Getter
@AllArgsConstructor
public enum BudgetSort {

    COUNT("count"),
    LOW("low");

    @JsonValue
    private final String code;

    public static BudgetSort fromCode(String code) {
        return Arrays.stream(values())
                .filter(sort -> sort.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
