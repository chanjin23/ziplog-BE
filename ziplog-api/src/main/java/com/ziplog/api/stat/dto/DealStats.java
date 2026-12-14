package com.ziplog.api.stat.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 추이 없는 매매·전세·월세 중위값 한 줄 (4.8 건물 목록). 월세는 적용한 보증금 구간 하나
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DealStats {

    private Stat sale;              // 매매가
    private Stat jeonse;            // 전세 보증금
    private WolseBandStat wolse;    // 월세 (dep 구간)

    // 세 칸 거래 수 합계 (4.8 정렬·0건 제외 기준)
    public long totalCount() {
        return sale.getCount() + jeonse.getCount() + wolse.getStat().getCount();
    }
}
