package com.ziplog.api.stat.dto;

import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.JeonseRatioLevel;
import com.ziplog.api.common.code.RatioBasis;
import com.ziplog.api.common.code.SizeBand;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 전세가율 (API.md §3.5) = 전세 보증금 중위값 ÷ 매매 중위값, 같은 유형·크기 구간
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JeonseRatio {

    private HouseType houseType;        // 주거 유형
    private SizeBand size;              // 계산한 크기 구간 (size=all 이면 전세 최다 구간)
    private BigDecimal ratio;           // 전세가율, 소수 둘째 자리. 매매·전세 중 하나라도 없으면 null
    private JeonseRatioLevel level;     // normal / caution / high. ratio 가 null 이면 null
    private RatioBasis basis;           // building / dong
    private long saleCount;             // 계산에 쓴 매매 건수
    private long jeonseCount;           // 계산에 쓴 전세 건수
    private boolean sampleShortage;     // 둘 중 하나라도 minSample 미만
}
