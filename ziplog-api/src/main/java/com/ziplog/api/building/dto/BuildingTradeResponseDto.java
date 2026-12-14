package com.ziplog.api.building.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.DealType;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 건물 개별 실거래 한 건 (API.md 4.11 content[])
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BuildingTradeResponseDto {

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate dealDate;         // 계약일

    private DealType dealType;          // sale / jeonse / wolse
    private Integer floor;              // 층
    private BigDecimal area;            // 전용면적 (㎡)
    private Long price;                 // 매매가 (만원). 매매만
    private Long deposit;               // 보증금 (만원). 전세·월세만
    private Long monthlyRent;           // 월세 (만원). 전세는 0, 매매는 null
    private ContractType contractType;  // new / renewal. 매매이거나 원천 값이 비면 null
    private boolean reporting;          // 최근 1개월(신고 진행 중) 거래
}
