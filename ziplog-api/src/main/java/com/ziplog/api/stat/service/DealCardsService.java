package com.ziplog.api.stat.service;

import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.stat.dto.DealCards;
import com.ziplog.api.stat.dto.DealStats;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.dto.SeoulStats;
import com.ziplog.api.stat.dto.Stat;
import com.ziplog.api.stat.dto.StatFilter;
import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.dto.TrendCard;
import com.ziplog.api.stat.dto.TrendPoint;
import com.ziplog.api.stat.dto.WolseBandStat;
import com.ziplog.api.stat.dto.WolseCard;
import com.ziplog.api.stat.repository.GroupStatRow;
import com.ziplog.api.stat.repository.RentStatRepository;
import com.ziplog.api.stat.repository.StatRow;
import com.ziplog.api.stat.repository.TradeStatRepository;
import com.ziplog.api.stat.repository.TrendRow;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 매매·전세·월세 중위값 조립 (SDD-004 §5.3·§5.4). SQL 은 단위(서울·구·동·건물)별 메서드로 나누고, 구간 판정 결과(kind)를
 * Stat·TrendPoint·DealCards 로 바꾸는 일은 여기 한 곳에서 한다. kind = sale / jeonse / d1 / d2 / d3
 */
@Service
@RequiredArgsConstructor
public class DealCardsService {

    private static final String SALE = "sale";
    private static final String JEONSE = "jeonse";
    private static final DateTimeFormatter DEAL_YM = DateTimeFormatter.ofPattern("yyyyMM");

    private final TradeStatRepository tradeStatRepository;
    private final RentStatRepository rentStatRepository;
    private final SettingProperties settingProperties;

    // 월세 구간: 요청 dep, 없으면 같은 필터로 서울 전체에서 월세 거래가 가장 많은 구간 (동률이면 앞 구간, D9)
    @Transactional(readOnly = true)
    public DepositBand resolveDepositBand(StatFilter filter) {
        if (filter.getDepositBand() != null) {
            return filter.getDepositBand();
        }
        Map<String, Long> counts = rentStatRepository.findSeoulWolseCounts(toQuery(filter, filter.getPeriod())).stream()
                .collect(Collectors.toMap(StatRow::getKind, StatRow::getCount));
        DepositBand most = DepositBand.values()[0];
        for (DepositBand band : DepositBand.values()) {
            if (counts.getOrDefault(band.getCode(), 0L) > counts.getOrDefault(most.getCode(), 0L)) {
                most = band;
            }
        }
        return most;
    }

    // 서울 전체 기간 중위값 (4.2)
    @Transactional(readOnly = true)
    public SeoulStats getSeoulStats(StatFilter filter) {
        StatQuery query = toQuery(filter, filter.getPeriod());
        Map<String, StatRow> rents = byKind(rentStatRepository.findSeoulStats(query));
        return SeoulStats.builder()
                .sale(toStat(tradeStatRepository.findSeoulStat(query)))
                .jeonse(toStat(rents.get(JEONSE)))
                .wolseBands(toWolseBands(rents))
                .build();
    }

    // 구 상세 카드 (4.4)
    @Transactional(readOnly = true)
    public DealCards getGuCards(String sggCd, StatFilter filter, DepositBand trendDep) {
        StatQuery query = toQuery(filter, filter.getPeriod());
        StatQuery trendQuery = toQuery(filter, filter.getTrendPeriod());
        return toDealCards(
                tradeStatRepository.findGuStat(sggCd, query),
                rentStatRepository.findGuStats(sggCd, query),
                tradeStatRepository.findGuTrend(sggCd, trendQuery),
                rentStatRepository.findGuTrend(sggCd, trendQuery),
                filter.getTrendPeriod(), trendDep);
    }

    // 동 상세 카드 (4.6)
    @Transactional(readOnly = true)
    public DealCards getDongCards(String bjdCd, StatFilter filter, DepositBand trendDep) {
        StatQuery query = toQuery(filter, filter.getPeriod());
        StatQuery trendQuery = toQuery(filter, filter.getTrendPeriod());
        return toDealCards(
                tradeStatRepository.findDongStat(bjdCd, query),
                rentStatRepository.findDongStats(bjdCd, query),
                tradeStatRepository.findDongTrend(bjdCd, trendQuery),
                rentStatRepository.findDongTrend(bjdCd, trendQuery),
                filter.getTrendPeriod(), trendDep);
    }

    // 건물 상세 카드 (4.9)
    @Transactional(readOnly = true)
    public DealCards getBuildingCards(Long buildingId, StatFilter filter, DepositBand trendDep) {
        StatQuery query = toQuery(filter, filter.getPeriod());
        StatQuery trendQuery = toQuery(filter, filter.getTrendPeriod());
        return toDealCards(
                tradeStatRepository.findBuildingStat(buildingId, query),
                rentStatRepository.findBuildingStats(buildingId, query),
                tradeStatRepository.findBuildingTrend(buildingId, trendQuery),
                rentStatRepository.findBuildingTrend(buildingId, trendQuery),
                filter.getTrendPeriod(), trendDep);
    }

    // 동 안 건물별 매매·전세·월세(dep 구간) 중위값 (4.8). 키는 buildingId, 기간 안 거래가 하나도 없는 건물은 맵에 없다
    @Transactional(readOnly = true)
    public Map<Long, DealStats> getStatsByBuilding(String bjdCd, StatFilter filter, DepositBand dep) {
        StatQuery query = toQuery(filter, filter.getPeriod());
        Map<String, Stat> sales = toGroupStats(tradeStatRepository.findStatsGroupByBuildingInDong(bjdCd, query), SALE);
        List<GroupStatRow> rentRows = rentStatRepository.findStatsGroupByBuildingInDong(bjdCd, query);
        Map<String, Stat> jeonses = toGroupStats(rentRows, JEONSE);
        Map<String, Stat> wolses = toGroupStats(rentRows, dep.getCode());

        Map<Long, DealStats> result = new HashMap<>();
        Stream.of(sales.keySet(), jeonses.keySet(), wolses.keySet())
                .flatMap(Set::stream)
                .distinct()
                .forEach(key -> result.put(Long.valueOf(key), DealStats.builder()
                        .sale(sales.getOrDefault(key, emptyStat()))
                        .jeonse(jeonses.getOrDefault(key, emptyStat()))
                        .wolse(new WolseBandStat(dep, wolses.getOrDefault(key, emptyStat())))
                        .build()));
        return result;
    }

    // 구별 deal 기준 중위값 (4.3). 거래 없는 구는 맵에 없다
    @Transactional(readOnly = true)
    public Map<String, Stat> getStatsByGu(StatFilter filter, DepositBand dep) {
        StatQuery query = toQuery(filter, filter.getPeriod());
        return filter.getDealType() == DealType.SALE
                ? toGroupStats(tradeStatRepository.findStatsGroupByGu(query), SALE)
                : toGroupStats(rentStatRepository.findStatsGroupByGu(query), dealKind(filter.getDealType(), dep));
    }

    // 동별 deal 기준 중위값 (4.5). sggCd 가 null 이면 서울 전체. 거래 없는 동은 맵에 없다
    @Transactional(readOnly = true)
    public Map<String, Stat> getStatsByDong(String sggCd, StatFilter filter, DepositBand dep) {
        StatQuery query = toQuery(filter, filter.getPeriod());
        if (filter.getDealType() == DealType.SALE) {
            return toGroupStats(sggCd == null
                    ? tradeStatRepository.findStatsGroupByDong(query)
                    : tradeStatRepository.findStatsGroupByDongInGu(sggCd, query), SALE);
        }
        return toGroupStats(sggCd == null
                ? rentStatRepository.findStatsGroupByDong(query)
                : rentStatRepository.findStatsGroupByDongInGu(sggCd, query), dealKind(filter.getDealType(), dep));
    }

    // 거래 없음 (count 0, median null)
    public Stat emptyStat() {
        return toStat(null, 0L);
    }

    private StatQuery toQuery(StatFilter filter, Period period) {
        return StatQuery.of(filter, period, settingProperties);
    }

    private DealCards toDealCards(StatRow saleRow, List<StatRow> rentRows, List<TrendRow> saleTrendRows,
            List<TrendRow> rentTrendRows, Period trendPeriod, DepositBand trendDep) {
        Map<String, StatRow> rents = byKind(rentRows);
        return DealCards.builder()
                .sale(new TrendCard(toStat(saleRow), toTrend(saleTrendRows, SALE, trendPeriod)))
                .jeonse(new TrendCard(toStat(rents.get(JEONSE)), toTrend(rentTrendRows, JEONSE, trendPeriod)))
                .wolse(WolseCard.builder()
                        .bands(toWolseBands(rents))
                        .trendDep(trendDep)
                        .trend(toTrend(rentTrendRows, trendDep.getCode(), trendPeriod))
                        .build())
                .build();
    }

    private List<WolseBandStat> toWolseBands(Map<String, StatRow> rents) {
        return Arrays.stream(DepositBand.values())
                .map(band -> new WolseBandStat(band, toStat(rents.get(band.getCode()))))
                .toList();
    }

    // 기간 안 모든 달을 채운다: 거래 없는 달은 count 0, median null. 마지막 달 reporting = true
    private List<TrendPoint> toTrend(List<TrendRow> rows, String kind, Period trendPeriod) {
        Map<String, TrendRow> byYm = new HashMap<>();
        rows.stream().filter(row -> kind.equals(row.getKind())).forEach(row -> byYm.put(row.getYm(), row));
        List<TrendPoint> trend = new ArrayList<>(trendPeriod.getMonths());
        for (YearMonth ym = trendPeriod.getFrom(); !ym.isAfter(trendPeriod.getTo()); ym = ym.plusMonths(1)) {
            TrendRow row = byYm.get(ym.format(DEAL_YM));
            trend.add(TrendPoint.builder()
                    .ym(ym)
                    .median(row == null ? null : row.getMedian())
                    .count(row == null ? 0L : row.getCount())
                    .reporting(ym.equals(trendPeriod.getTo()))
                    .build());
        }
        return trend;
    }

    private Map<String, Stat> toGroupStats(List<GroupStatRow> rows, String kind) {
        return rows.stream()
                .filter(row -> kind.equals(row.getKind()))
                .collect(Collectors.toMap(GroupStatRow::getGroupKey, row -> toStat(row.getMedian(), row.getCount())));
    }

    private static String dealKind(DealType dealType, DepositBand dep) {
        return dealType == DealType.JEONSE ? JEONSE : dep.getCode();
    }

    private static Map<String, StatRow> byKind(List<StatRow> rows) {
        return rows.stream().collect(Collectors.toMap(StatRow::getKind, Function.identity()));
    }

    private Stat toStat(StatRow row) {
        return row == null ? emptyStat() : toStat(row.getMedian(), row.getCount());
    }

    private Stat toStat(Long median, Long count) {
        long safeCount = count == null ? 0L : count;
        return new Stat(median, safeCount, safeCount < settingProperties.minSample());
    }
}
