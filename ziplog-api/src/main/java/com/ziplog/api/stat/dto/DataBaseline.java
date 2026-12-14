package com.ziplog.api.stat.dto;

import java.time.LocalDate;
import java.time.YearMonth;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 요청 하나가 쓰는 데이터 기준 (SDD-004 §5.1). 기간·추이는 모두 periodEndYm 에서 거꾸로 센다
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataBaseline {

    private LocalDate dataDate;     // 데이터 기준일 (core 반영 최신 시각의 KST 날짜, 반영 이력 없으면 null)
    private YearMonth periodEndYm;  // 집계 마지막 달 = 기준일 달의 전달
}
