package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import java.util.Arrays;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 거래 유형 (화면 필터 deal). DB 코드는 없다: 매매는 core.trade, 전세·월세는 core.rent.rent_type
 */
@Getter
@AllArgsConstructor
public enum DealType implements ApiCode {

    SALE("sale", "매매"),
    JEONSE("jeonse", "전세"),
    WOLSE("wolse", "월세");

    @JsonValue
    private final String code;     // API 코드 (URL 쿼리·응답)
    private final String label;    // 한글 라벨 (/api/meta 로만 노출)

    public static DealType fromCode(String code) {
        return Arrays.stream(values())
                .filter(type -> type.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
