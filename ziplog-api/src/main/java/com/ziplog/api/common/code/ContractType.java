package com.ziplog.api.common.code;

import com.fasterxml.jackson.annotation.JsonValue;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import java.util.Arrays;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 전월세 계약구분. 이름이 DB 코드(core.rent.contract_type)와 같다. NULL 은 신규로 본다 (SDD-004 D7)
 */
@Getter
@AllArgsConstructor
public enum ContractType implements ApiCode {

    NEW("new", "신규"),
    RENEWAL("renewal", "갱신");

    @JsonValue
    private final String code;     // API 코드 (URL 쿼리·응답)
    private final String label;    // 한글 라벨 (/api/meta 로만 노출)

    public static ContractType fromCode(String code) {
        return Arrays.stream(values())
                .filter(type -> type.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new GlobalException(ErrorCode.INVALID_PARAMETER));
    }
}
