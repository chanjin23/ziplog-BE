package com.ziplog.api.budget.dto;

import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.Period;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 예산으로 동 찾기 (API.md 4.12): 예산 안 실거래가 많은 동 순위 + 구별 건수(지도용)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BudgetRecommendationResponseDto {

    private Period period;          // 집계 기간
    private DealType deal;          // 거래 유형
    private long totalCount;        // 조건을 만족하는 동 수 (limit 무관)
    private List<Item> items;       // 동 순위
    private List<Gu> gus;           // 25개 구 전부

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {

        private int rank;                   // 순위 (1부터)
        private String bjdCd;               // 법정동코드
        private String dongName;            // 동 이름
        private String sggCd;               // 시군구코드
        private String guName;              // 구 이름
        private long count;                 // 예산 안 실거래 수
        private Long median;                // 예산 안 거래의 중위값 (만원). 월세면 월세
        private boolean sampleShortage;     // count < minSample (순위에서 빼지 않는다, F3-5)
        private HouseType mainHouseType;    // 예산 안 거래가 가장 많은 유형
        private JeonseRatio jeonseRatio;    // mainHouseType 의 동 기준 전세가율 (참고, 순위 무관)
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Gu {

        private String sggCd;               // 시군구코드
        private String name;                // 구 이름
        private long count;                 // 예산 안 실거래 수
    }
}
