package com.ziplog.api.region.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.dto.Stat;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 동별 지표 목록 (API.md 4.5)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DongListResponseDto {

    private Period period;          // 집계 기간
    private DealType deal;          // 적용된 거래 유형
    private DepositBand dep;        // 적용된 보증금 구간 (deal=wolse 일 때만)
    private List<Item> items;       // 동 목록

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {

        private String bjdCd;       // 법정동코드
        private String name;        // 동 이름
        private String sggCd;       // 시군구코드
        private String guName;      // 구 이름

        @JsonUnwrapped
        private Stat stat;          // deal 기준 중위값
    }
}
