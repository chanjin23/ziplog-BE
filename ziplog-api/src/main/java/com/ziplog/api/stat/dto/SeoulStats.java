package com.ziplog.api.stat.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 서울 전체 기간 중위값 (4.2). 추이는 없다
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeoulStats {

    private Stat sale;                      // 매매가
    private Stat jeonse;                    // 전세 보증금
    private List<WolseBandStat> wolseBands; // 보증금 구간별 월세

    // 매매 + 전세 + 월세 거래 수
    public long tradeCount() {
        return sale.getCount() + jeonse.getCount()
                + wolseBands.stream().mapToLong(band -> band.getStat().getCount()).sum();
    }
}
