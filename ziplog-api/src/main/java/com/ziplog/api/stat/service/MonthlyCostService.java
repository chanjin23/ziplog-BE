package com.ziplog.api.stat.service;

import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto.JeonseCost;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto.WolseCost;
import com.ziplog.api.stat.dto.StatFilter;
import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.repository.RentStatRepository;
import com.ziplog.api.stat.repository.StatRow;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 월 부담액 추정 (SDD-004 §5.5, PRD F4-5). 금리는 요청 rate(0~20%), 없으면 설정 defaultRate.
 * 월세는 적용한 보증금 구간(요청 dep, 없으면 서울 최다, D9) 안의 거래만
 */
@Service
@RequiredArgsConstructor
public class MonthlyCostService {

    private static final BigDecimal RATE_MAX = BigDecimal.valueOf(20);
    private static final String JEONSE = "jeonse";

    private final RentStatRepository rentStatRepository;
    private final DealCardsService dealCardsService;
    private final SettingProperties settingProperties;

    // 동 월 부담액 (4.7)
    @Transactional(readOnly = true)
    public MonthlyCostResponseDto getDongCosts(String bjdCd, StatFilter filter, BigDecimal rate) {
        BigDecimal appliedRate = resolveRate(rate);
        DepositBand dep = dealCardsService.resolveDepositBand(filter);
        return toResponse(appliedRate, dep, rentStatRepository.findDongCosts(bjdCd, appliedRate, toQuery(filter)));
    }

    // 건물 월 부담액 (4.10)
    @Transactional(readOnly = true)
    public MonthlyCostResponseDto getBuildingCosts(Long buildingId, StatFilter filter, BigDecimal rate) {
        BigDecimal appliedRate = resolveRate(rate);
        DepositBand dep = dealCardsService.resolveDepositBand(filter);
        return toResponse(appliedRate, dep, rentStatRepository.findBuildingCosts(buildingId, appliedRate, toQuery(filter)));
    }

    private BigDecimal resolveRate(BigDecimal rate) {
        if (rate == null) {
            return settingProperties.defaultRate();
        }
        if (rate.signum() < 0 || rate.compareTo(RATE_MAX) > 0) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER);
        }
        return rate;
    }

    private StatQuery toQuery(StatFilter filter) {
        return StatQuery.of(filter, filter.getPeriod(), settingProperties);
    }

    private static MonthlyCostResponseDto toResponse(BigDecimal rate, DepositBand dep, List<StatRow> rows) {
        Map<String, StatRow> byKind = rows.stream().collect(Collectors.toMap(StatRow::getKind, Function.identity()));
        StatRow jeonse = byKind.get(JEONSE);
        StatRow wolse = byKind.get(dep.getCode());
        return MonthlyCostResponseDto.builder()
                .rate(rate)
                .jeonse(new JeonseCost(jeonse == null ? null : jeonse.getMedian(), jeonse == null ? 0L : jeonse.getCount()))
                .wolse(new WolseCost(dep, wolse == null ? null : wolse.getMedian(), wolse == null ? 0L : wolse.getCount()))
                .build();
    }
}
