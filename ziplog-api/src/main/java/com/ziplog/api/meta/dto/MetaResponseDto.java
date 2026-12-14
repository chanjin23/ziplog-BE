package com.ziplog.api.meta.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.ziplog.api.common.config.SettingProperties.BudgetDefaults;
import com.ziplog.api.common.config.SettingProperties.DepositBandSetting;
import com.ziplog.api.common.config.SettingProperties.JeonseRatio;
import com.ziplog.api.common.config.SettingProperties.SizeBandSetting;
import com.ziplog.api.common.dto.CodeLabelDto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 설정값·코드 라벨·데이터 기준일 (API.md 5.1). 구간·기준값은 설정 레코드 모양 그대로 내보낸다
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MetaResponseDto {

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    private LocalDate dataDate;                 // 데이터 기준일 (반영 이력 없으면 null)

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM")
    private YearMonth periodEndYm;              // 집계 마지막 달

    private int trendMonths;                    // 추이 개월 수 (24)
    private List<CodeLabelDto> houseTypes;      // 주거 유형
    private List<CodeLabelDto> dealTypes;       // 거래 유형
    private List<CodeLabelDto> contractTypes;   // 전월세 계약구분 (4.11)
    private List<CodeLabelDto> jeonseRatioLevels;   // 전세가율 등급
    private List<CodeLabelDto> ratioBases;      // 전세가율 계산 단위
    private List<SizeBandSetting> sizeBands;    // {code, label, minArea, maxArea}
    private List<DepositBandSetting> depositBands;  // {code, label, min, max}
    private JeonseRatio jeonseRatio;            // {caution, high}
    private BigDecimal defaultRate;             // 월 부담액 기본 금리 (%)
    private int minSample;                      // 표본 부족 기준
    private int minSampleBuilding;              // 건물 단위 전세가율 최소 표본
    private BudgetDefaults budgetDefaults;      // 예산 입력 기본값
}
