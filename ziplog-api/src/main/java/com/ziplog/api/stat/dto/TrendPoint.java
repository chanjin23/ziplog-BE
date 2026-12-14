package com.ziplog.api.stat.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.YearMonth;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 월별 추이 한 점 (API.md §3.3)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrendPoint {

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM")
    private YearMonth ym;           // 월

    private Long median;            // 그 달 중위값 (만원)
    private long count;             // 그 달 거래 수
    private boolean reporting;      // 마지막 달만 true (신고 진행 중)
}
