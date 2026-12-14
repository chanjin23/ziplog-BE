package com.ziplog.api.stat.dto;

import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.SizeBand;
import java.math.BigDecimal;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 정규화된 공통 필터 (SDD-004 §5.2). 집계 SQL 에는 선택 필터 없이 늘 값이 채워진 파라미터로 넘긴다 (D2)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StatFilter {

    private List<HouseType> houseTypes;         // 주거 유형 (비어 있지 않음, 기본 3종 전부)
    private SizeBand sizeBand;                  // 크기 구간 (all 이면 null)
    private BigDecimal minArea;                 // 전용면적 하한 (초과, 제한 없음 -1)
    private BigDecimal maxArea;                 // 전용면적 상한 (이하, 제한 없음 99999)
    private Period period;                      // 중위값·거래 수 기간 (6 / 12개월)
    private Period trendPeriod;                 // 추이 기간 (24개월)
    private List<ContractType> contractTypes;   // 전월세 계약구분 (renew 미포함이면 NEW 만, D7)
    private DealType dealType;                  // 지도·순위 기준 거래 유형 (기본 전세)
    private DepositBand depositBand;            // 요청한 월세 보증금 구간 (없으면 null → 서울 최다 구간, §5.4)

    // SQL IN 파라미터용 DB 코드
    public List<String> houseTypeCodes() {
        return houseTypes.stream().map(Enum::name).toList();
    }

    // SQL IN 파라미터용 DB 코드. coalesce(contract_type, 'NEW') IN (:contractTypes)
    public List<String> contractTypeCodes() {
        return contractTypes.stream().map(Enum::name).toList();
    }
}
