package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import java.util.Arrays;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 건물 거래 내역 탭 (4.11 type). 공통 필터 deal 과 겹치지 않게 따로 둔다
 */
@Getter
@AllArgsConstructor
public enum TradeTab {

    ALL("all", List.of(DealType.SALE, DealType.JEONSE, DealType.WOLSE)),
    SALE("sale", List.of(DealType.SALE)),
    JEONSE("jeonse", List.of(DealType.JEONSE)),
    WOLSE("wolse", List.of(DealType.WOLSE));

    @JsonValue
    private final String code;
    private final List<DealType> dealTypes;     // 이 탭에 보이는 거래 유형

    public static TradeTab fromCode(String code) {
        return Arrays.stream(values())
                .filter(tab -> tab.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
