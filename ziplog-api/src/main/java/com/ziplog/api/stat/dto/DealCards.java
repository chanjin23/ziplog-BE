package com.ziplog.api.stat.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 매매·전세·월세 카드 3개 (API.md §3.4). 구·동·건물 상세가 같은 모양을 쓴다 (API1). 응답에는 @JsonUnwrapped 로 펼친다
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DealCards {

    private TrendCard sale;         // 매매가
    private TrendCard jeonse;       // 전세 보증금
    private WolseCard wolse;        // 월세
}
