package com.ziplog.api.stat.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.ziplog.api.common.code.DepositBand;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 보증금 구간 하나의 월세 중위값 (API.md §3.4 wolse.bands[])
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WolseBandStat {

    private DepositBand dep;        // 보증금 구간

    @JsonUnwrapped
    private Stat stat;              // 월세 중위값 (만원)
}
