package com.ziplog.api.region.service;

import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.DongSort;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.dto.DongDetailResponseDto;
import com.ziplog.api.region.dto.DongListResponseDto;
import com.ziplog.api.region.dto.DongSearchResponseDto;
import com.ziplog.api.region.dto.GuDetailResponseDto;
import com.ziplog.api.region.dto.GuListResponseDto;
import com.ziplog.api.region.dto.SeoulSummaryResponseDto;
import com.ziplog.api.region.entity.LegalDong;
import com.ziplog.api.region.entity.Region;
import com.ziplog.api.region.repository.LegalDongRepository;
import com.ziplog.api.region.repository.RegionRepository;
import com.ziplog.api.stat.dto.DataBaseline;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.dto.SeoulStats;
import com.ziplog.api.stat.dto.Stat;
import com.ziplog.api.stat.dto.StatFilter;
import com.ziplog.api.stat.repository.ActivityRepository;
import com.ziplog.api.stat.service.DealCardsService;
import com.ziplog.api.stat.service.FilterResolver;
import com.ziplog.api.stat.service.JeonseRatioService;
import com.ziplog.api.stat.service.MonthlyCostService;
import com.ziplog.api.stat.service.PeriodService;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 구·동 화면 조회 (API.md 4.1~4.6). 집계는 stat 이 하고 여기서는 머리글·목록을 조립한다
 */
@Service
@RequiredArgsConstructor
public class RegionService {

    public static final int SEARCH_LIMIT_MAX = 20;
    public static final int DONG_LIMIT_MAX = 50;

    private final LegalDongRepository legalDongRepository;
    private final RegionRepository regionRepository;
    private final ActivityRepository activityRepository;
    private final RegionValidate regionValidate;
    private final PeriodService periodService;
    private final FilterResolver filterResolver;
    private final DealCardsService dealCardsService;
    private final JeonseRatioService jeonseRatioService;
    private final MonthlyCostService monthlyCostService;

    // 동 이름 검색 (4.1). 필터와 무관하고, 거래 수는 추이와 같은 24개월
    @Transactional(readOnly = true)
    public List<DongSearchResponseDto> searchDongs(String q, int limit) {
        if (limit < 1 || limit > SEARCH_LIMIT_MAX) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER);
        }
        String keyword = q == null ? "" : q.trim();
        if (keyword.isEmpty()) {
            return List.of();
        }
        Period period = periodService.getTrendPeriod(periodService.getBaseline());
        return legalDongRepository.searchDongs(keyword, period.fromDate(), period.toDateExclusive(), limit).stream()
                .map(row -> new DongSearchResponseDto(
                        row.getSggCd(), row.getGuName(), row.getBjdCd(), row.getDongName(), row.getTradeCount()))
                .toList();
    }

    // 서울 전체 요약 (4.2)
    @Transactional(readOnly = true)
    public SeoulSummaryResponseDto getSeoulSummary(FilterRequestDto request) {
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        SeoulStats stats = dealCardsService.getSeoulStats(filter);
        return SeoulSummaryResponseDto.builder()
                .period(filter.getPeriod())
                .tradeCount(stats.tradeCount())
                .sale(stats.getSale())
                .jeonse(stats.getJeonse())
                .wolse(new SeoulSummaryResponseDto.Wolse(stats.getWolseBands()))
                .build();
    }

    // 구별 지표 목록 (4.3). 거래 없는 구도 25개 전부
    @Transactional(readOnly = true)
    public GuListResponseDto getGus(FilterRequestDto request) {
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        DepositBand dep = wolseBand(filter);
        Map<String, Stat> stats = dealCardsService.getStatsByGu(filter, dep);
        List<GuListResponseDto.Item> items = regionRepository.findAllByOrderBySggCdAsc().stream()
                .map(region -> new GuListResponseDto.Item(region.getSggCd(), guName(region),
                        stats.getOrDefault(region.getSggCd(), dealCardsService.emptyStat())))
                .toList();
        return new GuListResponseDto(filter.getPeriod(), filter.getDealType(), dep, items);
    }

    // 구 상세 (4.4)
    @Transactional(readOnly = true)
    public GuDetailResponseDto getGu(String sggCd, FilterRequestDto request) {
        Region region = regionValidate.validateGu(sggCd);
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        Period trend = filter.getTrendPeriod();
        return GuDetailResponseDto.builder()
                .sggCd(sggCd)
                .name(guName(region))
                .dongCount(legalDongRepository.countBySggCdAndLevelAndIsActiveTrue(sggCd, RegionValidate.LEVEL_UMD))
                .tradeCount24m(activityRepository.countDealsByGu(sggCd, trend.fromDate(), trend.toDateExclusive()))
                .period(filter.getPeriod())
                .cards(dealCardsService.getGuCards(sggCd, filter, dealCardsService.resolveDepositBand(filter)))
                .build();
    }

    // 동별 지표 목록 (4.5). sggCd 가 있으면 그 구의 활성 동 전부(bjdCd 순), 없으면 서울 전체에서 거래 있는 동을 정렬·상위 limit
    @Transactional(readOnly = true)
    public DongListResponseDto getDongs(String sggCd, int minCount, String sort, Integer limit,
            FilterRequestDto request) {
        if (minCount < 0) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER);
        }
        boolean inGu = sggCd != null && !sggCd.isBlank();
        DongSort dongSort = null;
        if (inGu) {
            regionValidate.validateGu(sggCd);
        } else {
            if (sort == null || limit == null || limit < 1 || limit > DONG_LIMIT_MAX) {
                throw new GlobalException(ErrorCode.INVALID_PARAMETER);
            }
            dongSort = DongSort.fromCode(sort);
        }
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        DepositBand dep = wolseBand(filter);
        Map<String, Stat> stats = dealCardsService.getStatsByDong(inGu ? sggCd : null, filter, dep);

        List<LegalDong> dongs = inGu
                ? legalDongRepository.findBySggCdAndLevelAndIsActiveTrueOrderByBjdCdAsc(sggCd, RegionValidate.LEVEL_UMD)
                : legalDongRepository.findSeoulActiveDongs();
        List<DongListResponseDto.Item> items = dongs.stream()
                .map(dong -> new DongListResponseDto.Item(dong.getBjdCd(), dong.getUmdNm(), dong.getSggCd(),
                        dong.getSggNm(), stats.getOrDefault(dong.getBjdCd(), dealCardsService.emptyStat())))
                .filter(item -> item.getStat().getCount() >= minCount)
                .filter(item -> inGu || item.getStat().getCount() > 0)
                .toList();
        if (!inGu) {
            items = items.stream().sorted(comparator(dongSort)).limit(limit).toList();
        }
        return new DongListResponseDto(filter.getPeriod(), filter.getDealType(), dep, items);
    }

    // 동 상세 (4.6)
    @Transactional(readOnly = true)
    public DongDetailResponseDto getDong(String bjdCd, FilterRequestDto request) {
        LegalDong dong = regionValidate.validateDong(bjdCd);
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        Period trend = filter.getTrendPeriod();
        return DongDetailResponseDto.builder()
                .bjdCd(bjdCd)
                .name(dong.getUmdNm())
                .sggCd(dong.getSggCd())
                .guName(dong.getSggNm())
                .buildingCount(activityRepository.countBuildingsByDong(bjdCd, trend.fromDate(), trend.toDateExclusive()))
                .tradeCount24m(activityRepository.countDealsByDong(bjdCd, trend.fromDate(), trend.toDateExclusive()))
                .period(filter.getPeriod())
                .cards(dealCardsService.getDongCards(bjdCd, filter, dealCardsService.resolveDepositBand(filter)))
                .jeonseRatios(jeonseRatioService.getDongRatios(bjdCd, filter))
                .build();
    }

    // 동 월 부담액 추정 (4.7)
    @Transactional(readOnly = true)
    public MonthlyCostResponseDto getDongMonthlyCosts(String bjdCd, BigDecimal rate, FilterRequestDto request) {
        regionValidate.validateDong(bjdCd);
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        return monthlyCostService.getDongCosts(bjdCd, filter, rate);
    }

    // 목록의 월세 구간: deal=wolse 일 때만 정한다
    private DepositBand wolseBand(StatFilter filter) {
        return filter.getDealType() == DealType.WOLSE ? dealCardsService.resolveDepositBand(filter) : null;
    }

    private static String guName(Region region) {
        return region.getLegalDong().getSggNm();
    }

    // high·low 는 중위값, count 는 거래 수. 같으면 bjdCd 순
    private static Comparator<DongListResponseDto.Item> comparator(DongSort sort) {
        Comparator<DongListResponseDto.Item> byMedian = Comparator.comparing(item -> item.getStat().getMedian());
        Comparator<DongListResponseDto.Item> primary = switch (sort) {
            case HIGH -> byMedian.reversed();
            case LOW -> byMedian;
            case COUNT -> Comparator.<DongListResponseDto.Item>comparingLong(item -> item.getStat().getCount()).reversed();
        };
        return primary.thenComparing(DongListResponseDto.Item::getBjdCd);
    }
}
