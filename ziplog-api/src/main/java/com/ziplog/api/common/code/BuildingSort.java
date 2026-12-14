package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import java.util.Arrays;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 동의 건물 목록 정렬 (4.8 sort). count 는 매매·전세·월세 거래 수 합계 많은 순, name 은 건물명 순
 */
@Getter
@AllArgsConstructor
public enum BuildingSort {

    COUNT("count"),
    NAME("name");

    @JsonValue
    private final String code;

    public static BuildingSort fromCode(String code) {
        return Arrays.stream(values())
                .filter(sort -> sort.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
