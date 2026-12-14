package com.ziplog.api.building.service;

import com.ziplog.api.building.dto.BuildingDetailResponseDto;
import com.ziplog.api.building.dto.BuildingListResponseDto;
import com.ziplog.api.building.dto.BuildingTradeResponseDto;
import com.ziplog.api.building.entity.Building;
import com.ziplog.api.building.repository.BuildingRepository;
import com.ziplog.api.building.repository.BuildingTradeRepository;
import com.ziplog.api.building.repository.BuildingTradeRow;
import com.ziplog.api.common.code.BuildingSort;
import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.TradeTab;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.dto.PageRequestDto;
import com.ziplog.api.common.dto.PageResponse;
import com.ziplog.api.region.entity.LegalDong;
import com.ziplog.api.region.repository.RegionRepository;
import com.ziplog.api.region.service.RegionValidate;
import com.ziplog.api.stat.dto.DealStats;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.dto.RatioTarget;
import com.ziplog.api.stat.dto.StatFilter;
import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.repository.ActivityRepository;
import com.ziplog.api.stat.service.DealCardsService;
import com.ziplog.api.stat.service.FilterResolver;
import com.ziplog.api.stat.service.JeonseRatioService;
import com.ziplog.api.stat.service.MonthlyCostService;
import com.ziplog.api.stat.service.PeriodService;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 건물 화면 API (API.md 4.8·4.9·4.11). 집계는 stat 에 맡기고 머리글·정렬·페이징만 한다
 */
@Service
@RequiredArgsConstructor
public class BuildingService {

    private final BuildingValidate buildingValidate;
    private final BuildingRepository buildingRepository;
    private final BuildingTradeRepository buildingTradeRepository;
    private final RegionValidate regionValidate;
    private final RegionRepository regionRepository;
    private final ActivityRepository activityRepository;
    private final FilterResolver filterResolver;
    private final PeriodService periodService;
    private final DealCardsService dealCardsService;
    private final JeonseRatioService jeonseRatioService;
    private final MonthlyCostService monthlyCostService;
    private final SettingProperties settingProperties;

    // 동의 건물 목록 (4.8). 기간 안 거래(매매 + 전세 + dep 구간 월세)가 0건인 건물은 뺀다
    @Transactional(readOnly = true)
    public PageResponse<BuildingListResponseDto> getBuildings(String bjdCd, String sort, FilterRequestDto request,
            PageRequestDto pageRequest) {
        regionValidate.validateDong(bjdCd);
        BuildingSort buildingSort = sort == null || sort.isBlank() ? BuildingSort.COUNT : BuildingSort.fromCode(sort);
        PageRequestDto paging = pageRequest.normalize();
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        DepositBand dep = dealCardsService.resolveDepositBand(filter);

        Map<Long, DealStats> stats = dealCardsService.getStatsByBuilding(bjdCd, filter, dep);
        stats.values().removeIf(stat -> stat.totalCount() == 0);
        List<Building> sorted = buildingRepository.findAllByBuildingIdIn(stats.keySet()).stream()
                .sorted(comparator(buildingSort, stats))
                .toList();
        List<Building> page = sorted.stream()
                .skip(paging.offset())
                .limit(paging.getPageSize())
                .toList();

        Map<Long, JeonseRatio> ratios = jeonseRatioService.getBuildingRatios(
                page.stream().map(building -> new RatioTarget(building.getBuildingId(), building.getHouseType(), bjdCd)).toList(),
                filter);
        List<BuildingListResponseDto> content = page.stream()
                .map(building -> BuildingListResponseDto.builder()
                        .buildingId(building.getBuildingId())
                        .name(building.getBuildingNm())
                        .houseType(building.getHouseType())
                        .jibun(building.getJibun())
                        .sale(stats.get(building.getBuildingId()).getSale())
                        .jeonse(stats.get(building.getBuildingId()).getJeonse())
                        .wolse(stats.get(building.getBuildingId()).getWolse())
                        .jeonseRatio(ratios.get(building.getBuildingId()))
                        .build())
                .toList();
        return PageResponse.of(content, paging.getPage(), paging.getPageSize(), sorted.size());
    }

    // 건물 상세 (4.9)
    @Transactional(readOnly = true)
    public BuildingDetailResponseDto getBuilding(Long buildingId, FilterRequestDto request) {
        Building building = buildingValidate.validateBuilding(buildingId);
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        Period trend = filter.getTrendPeriod();
        LegalDong dong = building.getLegalDong();
        String bjdCd = dong == null ? null : dong.getBjdCd();
        return BuildingDetailResponseDto.builder()
                .buildingId(buildingId)
                .name(building.getBuildingNm())
                .houseType(building.getHouseType())
                .sggCd(building.getSggCd())
                .guName(guName(building))
                .bjdCd(bjdCd)
                .dongName(dong == null ? null : dong.getUmdNm())
                .jibun(building.getJibun())
                .tradeCount24m(activityRepository.countDealsByBuilding(buildingId, trend.fromDate(), trend.toDateExclusive()))
                .areas(buildingRepository.findAreas(buildingId, trend.fromDate(), trend.toDateExclusive()))
                .period(filter.getPeriod())
                .cards(dealCardsService.getBuildingCards(buildingId, filter, dealCardsService.resolveDepositBand(filter)))
                .jeonseRatio(jeonseRatioService.getBuildingRatios(
                        List.of(new RatioTarget(buildingId, building.getHouseType(), bjdCd)), filter).get(buildingId))
                .build();
    }

    // 건물 월 부담액 추정 (4.10)
    @Transactional(readOnly = true)
    public MonthlyCostResponseDto getMonthlyCosts(Long buildingId, BigDecimal rate, FilterRequestDto request) {
        buildingValidate.validateBuilding(buildingId);
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        return monthlyCostService.getBuildingCosts(buildingId, filter, rate);
    }

    // 건물 개별 실거래 내역 (4.11). 기간은 항상 최근 24개월, period 필터는 쓰지 않는다
    @Transactional(readOnly = true)
    public PageResponse<BuildingTradeResponseDto> getTrades(Long buildingId, String type, FilterRequestDto request,
            PageRequestDto pageRequest) {
        buildingValidate.validateBuilding(buildingId);
        TradeTab tab = type == null || type.isBlank() ? TradeTab.ALL : TradeTab.fromCode(type);
        PageRequestDto paging = pageRequest.normalize();
        StatFilter filter = filterResolver.resolve(request, periodService.getBaseline());
        Period trend = filter.getTrendPeriod();
        StatQuery query = StatQuery.of(filter, trend, settingProperties);
        List<String> dealTypes = tab.getDealTypes().stream().map(DealType::getCode).toList();

        long total = buildingTradeRepository.countTrades(buildingId, dealTypes, query);
        List<BuildingTradeResponseDto> content = buildingTradeRepository
                .findTrades(buildingId, dealTypes, query, paging.getPageSize(), paging.offset()).stream()
                .map(row -> toTradeResponse(row, trend.getTo()))
                .toList();
        return PageResponse.of(content, paging.getPage(), paging.getPageSize(), total);
    }

    private BuildingTradeResponseDto toTradeResponse(BuildingTradeRow row, YearMonth reportingYm) {
        return BuildingTradeResponseDto.builder()
                .dealDate(row.getDealDate())
                .dealType(DealType.fromCode(row.getDealType()))
                .floor(row.getFloor())
                .area(row.getArea())
                .price(row.getPrice())
                .deposit(row.getDeposit())
                .monthlyRent(row.getMonthlyRent())
                .contractType(row.getContractType() == null ? null : ContractType.valueOf(row.getContractType()))
                .reporting(YearMonth.from(row.getDealDate()).equals(reportingYm))
                .build();
    }

    // 구 이름: 법정동이 있으면 거기서, 매칭 실패 건물은 core.region 의 구에서
    private String guName(Building building) {
        if (building.getLegalDong() != null) {
            return building.getLegalDong().getSggNm();
        }
        return regionRepository.findById(building.getSggCd())
                .map(region -> region.getLegalDong().getSggNm())
                .orElse(null);
    }

    // count 는 거래 수 합계 많은 순, name 은 건물명 순. 같으면 buildingId 순
    private static Comparator<Building> comparator(BuildingSort sort, Map<Long, DealStats> stats) {
        Comparator<Building> primary = switch (sort) {
            case COUNT -> Comparator.<Building>comparingLong(b -> stats.get(b.getBuildingId()).totalCount()).reversed();
            case NAME -> Comparator.comparing(Building::getBuildingNm, Comparator.nullsLast(Comparator.naturalOrder()));
        };
        return primary.thenComparing(Building::getBuildingId);
    }
}
