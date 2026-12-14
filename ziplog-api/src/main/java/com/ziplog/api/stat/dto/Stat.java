package com.ziplog.api.stat.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 중위값 (API.md §3.2). 거래가 없으면 median null, count 0
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Stat {

    private Long median;            // 중위값 (만원)
    private long count;             // 거래 수
    private boolean sampleShortage; // count < minSample
}
