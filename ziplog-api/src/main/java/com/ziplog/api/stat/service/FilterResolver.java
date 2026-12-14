package com.ziplog.api.stat.service;

import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.common.config.SettingProperties.SizeBandSetting;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.stat.dto.DataBaseline;
import com.ziplog.api.stat.dto.StatFilter;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 공통 필터 쿼리(API.md §2.1) → StatFilter 정규화 (SDD-004 §5.2). 허용 값 밖은 400 COMMON-001.
 * dep 를 생략했을 때의 기본 구간(서울 최다, §5.4)은 집계가 필요해 월세 집계 쪽에서 채운다
 */
@Component
@RequiredArgsConstructor
public class FilterResolver {

    public static final BigDecimal AREA_UNBOUNDED_MIN = BigDecimal.valueOf(-1);
    public static final BigDecimal AREA_UNBOUNDED_MAX = BigDecimal.valueOf(99999);
    private static final String SIZE_ALL = "all";
    private static final String RENEW_INCLUDED = "1";
    private static final int DEFAULT_PERIOD = 12;
    private static final Set<Integer> PERIODS = Set.of(6, 12);

    private final SettingProperties settingProperties;
    private final PeriodService periodService;

    public StatFilter resolve(FilterRequestDto request, DataBaseline baseline) {
        SizeBand sizeBand = resolveSizeBand(request.getSize());
        SizeBandSetting sizeSetting = sizeBand == null ? null : settingProperties.sizeBand(sizeBand);
        return StatFilter.builder()
                .houseTypes(resolveHouseTypes(request.getHouse()))
                .sizeBand(sizeBand)
                .minArea(sizeSetting == null || sizeSetting.minArea() == null ? AREA_UNBOUNDED_MIN : sizeSetting.minArea())
                .maxArea(sizeSetting == null || sizeSetting.maxArea() == null ? AREA_UNBOUNDED_MAX : sizeSetting.maxArea())
                .period(periodService.getPeriod(baseline, resolvePeriod(request.getPeriod())))
                .trendPeriod(periodService.getTrendPeriod(baseline))
                .contractTypes(RENEW_INCLUDED.equals(request.getRenew())
                        ? List.of(ContractType.NEW, ContractType.RENEWAL)
                        : List.of(ContractType.NEW))
                .dealType(isBlank(request.getDeal()) ? DealType.JEONSE : DealType.fromCode(request.getDeal()))
                .depositBand(isBlank(request.getDep()) ? null : DepositBand.fromCode(request.getDep()))
                .build();
    }

    // 모르는 값은 무시하고, 남는 값이 없으면 3종 전부 (데모 readFilters)
    private List<HouseType> resolveHouseTypes(String house) {
        if (isBlank(house)) {
            return List.of(HouseType.values());
        }
        Set<String> codes = Arrays.stream(house.split(",")).map(String::trim).collect(Collectors.toSet());
        List<HouseType> houseTypes = Arrays.stream(HouseType.values())
                .filter(type -> codes.contains(type.getCode()))
                .toList();
        return houseTypes.isEmpty() ? List.of(HouseType.values()) : houseTypes;
    }

    private SizeBand resolveSizeBand(String size) {
        return isBlank(size) || SIZE_ALL.equals(size) ? null : SizeBand.fromCode(size);
    }

    private int resolvePeriod(String period) {
        if (isBlank(period)) {
            return DEFAULT_PERIOD;
        }
        try {
            int months = Integer.parseInt(period);
            if (PERIODS.contains(months)) {
                return months;
            }
        } catch (NumberFormatException ignored) {
            // 아래에서 400
        }
        throw new GlobalException(ErrorCode.INVALID_PARAMETER);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
