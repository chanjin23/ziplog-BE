package com.ziplog.api.stat.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 매매·전세 카드: Stat + 24개월 추이 (API.md §3.4)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrendCard {

    @JsonUnwrapped
    private Stat stat;              // 기간 중위값

    private List<TrendPoint> trend; // 24개월, 오래된 달부터
}
