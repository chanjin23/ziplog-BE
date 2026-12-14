package com.ziplog.api.stat.dto;

import com.ziplog.api.common.code.DepositBand;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 월세 카드: 구간별 중위값 + 한 구간의 추이 (API.md §3.4)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WolseCard {

    private List<WolseBandStat> bands;  // depositBands 순서
    private DepositBand trendDep;       // 추이 구간 (요청 dep, 없으면 서울 최다 구간)
    private List<TrendPoint> trend;     // trendDep 구간의 24개월 추이
}
