package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import java.util.Arrays;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 월세 보증금 구간. 코드·개수는 고정이고 라벨·경계는 설정 deposit-bands 에서 읽는다 (SDD-004 §5.3)
 */
@Getter
@AllArgsConstructor
public enum DepositBand {

    D1("d1"),
    D2("d2"),
    D3("d3");

    @JsonValue
    private final String code;     // API 코드 (URL 쿼리·응답)

    public static DepositBand fromCode(String code) {
        return Arrays.stream(values())
                .filter(band -> band.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
