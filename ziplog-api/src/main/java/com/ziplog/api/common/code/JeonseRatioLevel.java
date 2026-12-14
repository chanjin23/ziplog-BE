package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import java.util.Arrays;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 전세가율 등급. 기준은 설정 jeonse-ratio (caution 미만 normal, high 이상 high)
 */
@Getter
@AllArgsConstructor
public enum JeonseRatioLevel implements ApiCode {

    NORMAL("normal", "일반"),
    CAUTION("caution", "주의"),
    HIGH("high", "높음");

    @JsonValue
    private final String code;     // API 코드 (URL 쿼리·응답)
    private final String label;    // 한글 라벨 (/api/meta 로만 노출)

    public static JeonseRatioLevel fromCode(String code) {
        return Arrays.stream(values())
                .filter(type -> type.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
