package com.ziplog.api.building.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.stat.dto.DealCards;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.Period;
import java.math.BigDecimal;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 건물 상세 (API.md 4.9): 머리글 + 매매·전세·월세 카드 + 전세가율
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BuildingDetailResponseDto {

    private Long buildingId;            // 건물 ID
    private String name;                // 건물명
    private HouseType houseType;        // 주거 유형
    private String sggCd;               // 시군구코드
    private String guName;              // 구 이름
    private String bjdCd;               // 법정동코드 (매칭 실패면 null)
    private String dongName;            // 동 이름 (매칭 실패면 null)
    private String jibun;               // 지번
    private long tradeCount24m;         // 최근 24개월 전체 거래 수 (필터 무관)
    private List<BigDecimal> areas;     // 최근 24개월 거래된 전용면적 (중복 제거, 오름차순)
    private Period period;              // 집계 기간

    @JsonUnwrapped
    private DealCards cards;            // sale, jeonse, wolse

    private JeonseRatio jeonseRatio;    // 건물 우선, 부족하면 동 × 유형 × 크기
}
