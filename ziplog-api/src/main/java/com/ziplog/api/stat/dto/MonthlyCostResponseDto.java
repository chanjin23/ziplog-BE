package com.ziplog.api.stat.dto;

import com.ziplog.api.common.code.DepositBand;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 월 부담액 추정 (API.md 4.7·4.10) = 월세 + 보증금 × 금리 ÷ 12, 거래마다 계산한 뒤 중위값 (만원/월)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthlyCostResponseDto {

    private BigDecimal rate;        // 적용 금리 (%)
    private JeonseCost jeonse;      // 전세 (월세 0)
    private WolseCost wolse;        // 월세 (dep 구간)

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JeonseCost {

        private Long median;        // 월 부담액 중위값 (만원/월)
        private long count;         // 전세 거래 수
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WolseCost {

        private DepositBand dep;    // 적용 보증금 구간 (요청 dep, 없으면 서울 최다 구간)
        private Long median;        // 월 부담액 중위값 (만원/월)
        private long count;         // 월세 거래 수
    }
}
