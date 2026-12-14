package com.ziplog.api.budget.service;

import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto;
import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto.Gu;
import com.ziplog.api.budget.dto.BudgetRecommendationResponseDto.Item;
import com.ziplog.api.budget.dto.BudgetSearchRequestDto;
import com.ziplog.api.budget.repository.BudgetRepository;
import com.ziplog.api.budget.repository.BudgetRow;
import com.ziplog.api.common.code.BudgetSort;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.RentType;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.entity.LegalDong;
import com.ziplog.api.region.repository.LegalDongRepository;
import com.ziplog.api.region.repository.RegionRepository;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.StatFilter;
import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.service.FilterResolver;
import com.ziplog.api.stat.service.JeonseRatioService;
import com.ziplog.api.stat.service.PeriodService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 예산으로 동 찾기 (API.md 4.12, PRD F3). 조건과 예산을 모두 만족하는 실거래 수로 동 순위를 낸다.
 * 표본 부족 동도 순위에 넣고 표시만 한다 (F3-5). 전세가율은 참고로만 붙인다 (F3-6)
 */
@Service
@RequiredArgsConstructor
public class BudgetService {

    public static final int DEFAULT_LIMIT = 50;
    public static final int LIMIT_MAX = 100;
    private static final String GU = "gu";
    private static final String DONG = "dong";
    private static final String DONG_TYPE = "dongType";

    private final BudgetRepository budgetRepository;
    private final LegalDongRepository legalDongRepository;
    private final RegionRepository regionRepository;
    private final FilterResolver filterResolver;
    private final PeriodService periodService;
    private final JeonseRatioService jeonseRatioService;
    private final SettingProperties settingProperties;

    @Transactional(readOnly = true)
    public BudgetRecommendationResponseDto getRecommendations(FilterRequestDto request, BudgetSearchRequestDto budget) {
        if (request.getDeal() == null || request.getDeal().isBlank()) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER);
        }
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        DealType deal = filter.getDealType();
        BudgetSort sort = budget.getSort() == null || budget.getSort().isBlank()
                ? BudgetSort.COUNT : BudgetSort.fromCode(budget.getSort());
        int limit = resolveLimit(budget.getLimit());
        List<BudgetRow> rows = findRows(deal, budget, StatQuery.of(filter, filter.getPeriod(), settingProperties));

        // 동별 중위값·건수 (법정동 매칭 실패 거래는 구 건수에만 들어간다)
        Map<String, BudgetRow> dongs = rows.stream()
                .filter(row -> DONG.equals(row.getLevel()) && row.getGroupKey() != null)
                .collect(Collectors.toMap(BudgetRow::getGroupKey, Function.identity()));
        Map<String, Map<HouseType, Long>> typeCounts = new HashMap<>();
        rows.stream()
                .filter(row -> DONG_TYPE.equals(row.getLevel()) && row.getGroupKey() != null)
                .forEach(row -> typeCounts.computeIfAbsent(row.getGroupKey(), key -> new EnumMap<>(HouseType.class))
                        .put(HouseType.valueOf(row.getHouseType()), row.getCount()));
        Map<String, Long> guCounts = rows.stream()
                .filter(row -> GU.equals(row.getLevel()))
                .collect(Collectors.toMap(BudgetRow::getGroupKey, BudgetRow::getCount));

        List<BudgetRow> ranked = dongs.values().stream()
                .sorted(comparator(sort))
                .limit(limit)
                .toList();
        Map<String, HouseType> mainTypes = new LinkedHashMap<>();
        ranked.forEach(row -> mainTypes.put(row.getGroupKey(), mainHouseType(typeCounts.get(row.getGroupKey()))));
        Map<String, JeonseRatio> ratios = jeonseRatioService.getDongRatios(mainTypes, filter);
        Map<String, LegalDong> names = legalDongRepository.findAllById(mainTypes.keySet()).stream()
                .collect(Collectors.toMap(LegalDong::getBjdCd, Function.identity()));

        List<Item> items = new ArrayList<>(ranked.size());
        for (BudgetRow row : ranked) {
            String bjdCd = row.getGroupKey();
            LegalDong dong = names.get(bjdCd);
            items.add(Item.builder()
                    .rank(items.size() + 1)
                    .bjdCd(bjdCd)
                    .dongName(dong == null ? null : dong.getUmdNm())
                    .sggCd(bjdCd.substring(0, 5))
                    .guName(dong == null ? null : dong.getSggNm())
                    .count(row.getCount())
                    .median(row.getMedian())
                    .sampleShortage(row.getCount() < settingProperties.minSample())
                    .mainHouseType(mainTypes.get(bjdCd))
                    .jeonseRatio(ratios.get(bjdCd))
                    .build());
        }
        List<Gu> gus = regionRepository.findAllByOrderBySggCdAsc().stream()
                .map(region -> new Gu(region.getSggCd(), region.getLegalDong().getSggNm(),
                        guCounts.getOrDefault(region.getSggCd(), 0L)))
                .toList();
        return BudgetRecommendationResponseDto.builder()
                .period(filter.getPeriod())
                .deal(deal)
                .totalCount(dongs.size())
                .items(items)
                .gus(gus)
                .build();
    }

    // 거래 유형별 필수 상한이 없으면 BUDGET-001, 음수면 COMMON-001
    private List<BudgetRow> findRows(DealType deal, BudgetSearchRequestDto budget, StatQuery query) {
        return switch (deal) {
            case SALE -> budgetRepository.findSaleBudget(required(budget.getMaxPrice()), query);
            case JEONSE -> budgetRepository.findRentBudget(RentType.JEONSE.name(), required(budget.getMaxDeposit()),
                    Long.MAX_VALUE, query);
            case WOLSE -> budgetRepository.findRentBudget(RentType.WOLSE.name(), required(budget.getMaxDeposit()),
                    required(budget.getMaxRent()), query);
        };
    }

    private static long required(Long limit) {
        if (limit == null) {
            throw new GlobalException(ErrorCode.BUDGET_LIMIT_REQUIRED);
        }
        if (limit < 0) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER);
        }
        return limit;
    }

    private static int resolveLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        if (limit < 1 || limit > LIMIT_MAX) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER);
        }
        return limit;
    }

    // 예산 안 거래가 가장 많은 유형. 같으면 유형 순서(아파트 → 빌라 → 오피스텔)가 앞선 것
    private static HouseType mainHouseType(Map<HouseType, Long> counts) {
        HouseType main = null;
        for (HouseType type : HouseType.values()) {
            long count = counts == null ? 0L : counts.getOrDefault(type, 0L);
            if (count > 0 && (main == null || count > counts.get(main))) {
                main = type;
            }
        }
        return main;
    }

    // count 는 거래 많은 순, low 는 중위값 낮은 순(같으면 거래 많은 순). 마지막은 bjdCd 순
    private static Comparator<BudgetRow> comparator(BudgetSort sort) {
        Comparator<BudgetRow> byCount = Comparator.<BudgetRow>comparingLong(BudgetRow::getCount).reversed();
        Comparator<BudgetRow> primary = switch (sort) {
            case COUNT -> byCount;
            case LOW -> Comparator.comparing(BudgetRow::getMedian).thenComparing(byCount);
        };
        return primary.thenComparing(BudgetRow::getGroupKey);
    }
}
