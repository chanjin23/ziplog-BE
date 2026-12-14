package com.ziplog.api.region.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.ziplog.api.stat.dto.DealCards;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.Period;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 동 상세 (API.md 4.6): 머리글 + 매매·전세·월세 카드 + 유형별 전세가율
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DongDetailResponseDto {

    private String bjdCd;           // 법정동코드
    private String name;            // 동 이름
    private String sggCd;           // 시군구코드
    private String guName;          // 구 이름
    private long buildingCount;     // 최근 24개월 거래가 있는 건물 수
    private long tradeCount24m;     // 최근 24개월 전체 거래 수 (필터 무관)
    private Period period;          // 집계 기간

    @JsonUnwrapped
    private DealCards cards;        // sale, jeonse, wolse

    private List<JeonseRatio> jeonseRatios;     // house 필터의 유형마다 1개, basis 는 dong
}
