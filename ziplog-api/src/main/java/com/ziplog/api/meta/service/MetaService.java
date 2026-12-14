package com.ziplog.api.meta.service;

import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.JeonseRatioLevel;
import com.ziplog.api.common.code.RatioBasis;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.common.dto.CodeLabelDto;
import com.ziplog.api.meta.dto.MetaResponseDto;
import com.ziplog.api.stat.dto.DataBaseline;
import com.ziplog.api.stat.service.PeriodService;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 설정값·기준일 조회 (API.md 5.1). MVP 설정은 application.yaml 에서 읽는다
 */
@Service
@RequiredArgsConstructor
public class MetaService {

    private final SettingProperties settingProperties;
    private final PeriodService periodService;

    @Transactional(readOnly = true)
    public MetaResponseDto getMeta() {
        DataBaseline baseline = periodService.getBaseline();
        return MetaResponseDto.builder()
                .dataDate(baseline.getDataDate())
                .periodEndYm(baseline.getPeriodEndYm())
                .trendMonths(PeriodService.TREND_MONTHS)
                .houseTypes(Arrays.stream(HouseType.values()).map(CodeLabelDto::of).toList())
                .dealTypes(Arrays.stream(DealType.values()).map(CodeLabelDto::of).toList())
                .contractTypes(Arrays.stream(ContractType.values()).map(CodeLabelDto::of).toList())
                .jeonseRatioLevels(Arrays.stream(JeonseRatioLevel.values()).map(CodeLabelDto::of).toList())
                .ratioBases(Arrays.stream(RatioBasis.values()).map(CodeLabelDto::of).toList())
                .sizeBands(settingProperties.sizeBands())
                .depositBands(settingProperties.depositBands())
                .jeonseRatio(settingProperties.jeonseRatio())
                .defaultRate(settingProperties.defaultRate())
                .minSample(settingProperties.minSample())
                .minSampleBuilding(settingProperties.minSampleBuilding())
                .budgetDefaults(settingProperties.budgetDefaults())
                .build();
    }
}
