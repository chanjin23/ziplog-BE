package com.ziplog.api.stat.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 집계 기간 (API.md §3.1). SQL 범위는 deal_date >= fromDate() AND deal_date < toDateExclusive() 로 건다 (SDD-004 §5.1)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Period {

    private int months;             // 개월 수 (6, 12, 추이 24)

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM")
    private YearMonth from;         // 시작 월

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM")
    private YearMonth to;           // 끝 월

    // 시작 월 1일 (포함)
    public LocalDate fromDate() {
        return from.atDay(1);
    }

    // 끝 월 다음 달 1일 (미포함)
    public LocalDate toDateExclusive() {
        return to.plusMonths(1).atDay(1);
    }
}
