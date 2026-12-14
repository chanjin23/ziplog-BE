package com.ziplog.api.common.dto;

import com.ziplog.api.common.code.ApiCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 코드값과 한글 라벨 한 쌍 (/api/meta)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeLabelDto {

    private String code;            // 소문자 API 코드
    private String label;           // 한글 라벨

    public static CodeLabelDto of(ApiCode apiCode) {
        return new CodeLabelDto(apiCode.getCode(), apiCode.getLabel());
    }
}
