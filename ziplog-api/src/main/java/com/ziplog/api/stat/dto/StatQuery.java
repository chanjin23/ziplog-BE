package com.ziplog.api.stat.dto;

import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.common.config.SettingProperties;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 집계 SQL 파라미터 묶음 (SDD-004 §5.3). 모든 값이 채워져 있어 SQL 에 선택 필터가 없다. 네이티브 쿼리에서 :#{#q.필드} 로 읽는다
 */
@Getter
@Builder
@AllArgsConstructor
public class StatQuery {

    private List<String> houseTypes;        // 주거 유형 DB 코드
    private BigDecimal minArea;             // 전용면적 하한 (초과)
    private BigDecimal maxArea;             // 전용면적 상한 (이하)
    private List<String> contractTypes;     // 전월세 계약구분 DB 코드 (NULL 은 NEW 로 본다)
    private LocalDate fromDate;             // deal_date 하한 (포함)
    private LocalDate toDate;               // deal_date 상한 (미포함)
    private Long dep1Max;                   // 보증금 d1 상한 (이하)
    private Long dep2Max;                   // 보증금 d2 상한 (이하), 그 위는 d3
    private BigDecimal size1Max;            // 크기 r1 상한 (이하)
    private BigDecimal size2Max;            // 크기 r15 상한 (이하)
    private BigDecimal size3Max;            // 크기 r2 상한 (이하), 그 위는 r3

    // 필터 + 기간 + 설정 구간 경계 → SQL 파라미터
    public static StatQuery of(StatFilter filter, Period period, SettingProperties settings) {
        return StatQuery.builder()
                .houseTypes(filter.houseTypeCodes())
                .minArea(filter.getMinArea())
                .maxArea(filter.getMaxArea())
                .contractTypes(filter.contractTypeCodes())
                .fromDate(period.fromDate())
                .toDate(period.toDateExclusive())
                .dep1Max(settings.depositBand(DepositBand.D1).max())
                .dep2Max(settings.depositBand(DepositBand.D2).max())
                .size1Max(settings.sizeBand(SizeBand.R1).maxArea())
                .size2Max(settings.sizeBand(SizeBand.R15).maxArea())
                .size3Max(settings.sizeBand(SizeBand.R2).maxArea())
                .build();
    }
}
