package com.ziplog.api.region.dto;

import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.dto.Stat;
import com.ziplog.api.stat.dto.WolseBandStat;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 서울 전체 요약 (API.md 4.2). 추이는 없다
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeoulSummaryResponseDto {

    private Period period;          // 집계 기간
    private long tradeCount;        // 매매 + 전세 + 월세 거래 수
    private Stat sale;              // 매매가 중위값
    private Stat jeonse;            // 전세 보증금 중위값
    private Wolse wolse;            // 보증금 구간별 월세

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Wolse {

        private List<WolseBandStat> bands;  // depositBands 순서
    }
}
