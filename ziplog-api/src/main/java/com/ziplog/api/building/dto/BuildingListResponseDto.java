package com.ziplog.api.building.dto;

import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.Stat;
import com.ziplog.api.stat.dto.WolseBandStat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 동의 건물 목록 한 줄 (API.md 4.8 content[])
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BuildingListResponseDto {

    private Long buildingId;            // 건물 ID
    private String name;                // 건물명
    private HouseType houseType;        // 주거 유형
    private String jibun;               // 지번
    private Stat sale;                  // 매매
    private Stat jeonse;                // 전세
    private WolseBandStat wolse;        // 월세 (dep 구간)
    private JeonseRatio jeonseRatio;    // 건물 우선, 부족하면 동 기준
}
