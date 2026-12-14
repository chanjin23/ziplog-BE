package com.ziplog.api.region.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.ziplog.api.stat.dto.DealCards;
import com.ziplog.api.stat.dto.Period;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 구 상세 (API.md 4.4): 머리글 + 매매·전세·월세 카드
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GuDetailResponseDto {

    private String sggCd;           // 시군구코드
    private String name;            // 구 이름
    private long dongCount;         // 활성 법정동 수
    private long tradeCount24m;     // 최근 24개월 전체 거래 수 (필터 무관)
    private Period period;          // 집계 기간

    @JsonUnwrapped
    private DealCards cards;        // sale, jeonse, wolse
}
