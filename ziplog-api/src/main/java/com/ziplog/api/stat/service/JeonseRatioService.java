package com.ziplog.api.stat.service;

import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.JeonseRatioLevel;
import com.ziplog.api.common.code.RatioBasis;
import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.stat.dto.JeonseRatio;
import com.ziplog.api.stat.dto.RatioTarget;
import com.ziplog.api.stat.dto.StatFilter;
import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.repository.JeonseRatioRepository;
import com.ziplog.api.stat.repository.RatioCellRow;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 전세가율 (SDD-004 §5.5, PRD F4). 기간·유형·갱신 필터는 화면과 같고, 크기는 구간별로 묶어 둔 뒤 여기서 고른다.
 * <ul>
 *   <li>크기: 요청 size, all 이면 그 계산 단위에서 전세 거래가 가장 많은 구간 (같으면 매매 많은 구간, 그다음 앞 구간, D10)</li>
 *   <li>건물: 건물 × 크기의 매매·전세가 모두 minSampleBuilding 이상이면 building, 아니면 같은 크기의 동 × 유형으로 dong</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class JeonseRatioService {

    private static final String SALE = "sale";
    private static final String JEONSE = "jeonse";
    private static final Cell EMPTY = new Cell(null, 0L);

    private final JeonseRatioRepository jeonseRatioRepository;
    private final SettingProperties settingProperties;

    // 동 상세 (4.6): house 필터의 유형마다 하나, basis 는 dong
    @Transactional(readOnly = true)
    public List<JeonseRatio> getDongRatios(String bjdCd, StatFilter filter) {
        Cells cells = Cells.of(jeonseRatioRepository.findDongCells(bjdCd, toQuery(filter)));
        return filter.getHouseTypes().stream()
                .map(type -> dongRatio(cells, type, filter))
                .toList();
    }

    // 여러 동의 지정 유형 하나씩 (4.12 결과 동의 mainHouseType). 키는 bjdCd
    @Transactional(readOnly = true)
    public Map<String, JeonseRatio> getDongRatios(Map<String, HouseType> targets, StatFilter filter) {
        if (targets.isEmpty()) {
            return Map.of();
        }
        Map<String, Cells> cells = Cells.groupBy(jeonseRatioRepository.findDongCellsIn(targets.keySet(), toQuery(filter)));
        Map<String, JeonseRatio> ratios = new HashMap<>();
        targets.forEach((bjdCd, type) -> ratios.put(bjdCd, dongRatio(cells.getOrDefault(bjdCd, Cells.EMPTY), type, filter)));
        return ratios;
    }

    // 건물 (4.8·4.9): 건물 우선, 표본이 모자라면 같은 크기 구간의 동 × 유형으로 대신 (F4-2)
    @Transactional(readOnly = true)
    public Map<Long, JeonseRatio> getBuildingRatios(List<RatioTarget> targets, StatFilter filter) {
        if (targets.isEmpty()) {
            return Map.of();
        }
        StatQuery query = toQuery(filter);
        Map<String, Cells> buildingCells = Cells.groupBy(jeonseRatioRepository.findBuildingCells(
                targets.stream().map(RatioTarget::buildingId).toList(), query));
        Map<String, Cells> dongCells = new HashMap<>();

        Map<Long, JeonseRatio> ratios = new HashMap<>();
        for (RatioTarget target : targets) {
            HouseType type = target.houseType();
            if (!filter.getHouseTypes().contains(type)) {
                // house 필터에 없는 유형: 카드와 같이 거래 0건으로 본다
                SizeBand band = filter.getSizeBand() == null ? SizeBand.values()[0] : filter.getSizeBand();
                ratios.put(target.buildingId(), toRatio(type, band, RatioBasis.BUILDING, EMPTY, EMPTY));
                continue;
            }
            Cells own = buildingCells.getOrDefault(String.valueOf(target.buildingId()), Cells.EMPTY);
            Cells dong = target.bjdCd() == null ? null : dongCells.computeIfAbsent(target.bjdCd(),
                    bjdCd -> Cells.of(jeonseRatioRepository.findDongCells(bjdCd, query)));
            SizeBand band = pickBand(filter.getSizeBand(), own, dong, type);
            Cell sale = own.get(type, band, SALE);
            Cell jeonse = own.get(type, band, JEONSE);
            int minSampleBuilding = settingProperties.minSampleBuilding();
            boolean enough = sale.count() >= minSampleBuilding && jeonse.count() >= minSampleBuilding;
            ratios.put(target.buildingId(), enough || dong == null
                    ? toRatio(type, band, RatioBasis.BUILDING, sale, jeonse)
                    : toRatio(type, band, RatioBasis.DONG, dong.get(type, band, SALE), dong.get(type, band, JEONSE)));
        }
        return ratios;
    }

    private JeonseRatio dongRatio(Cells cells, HouseType type, StatFilter filter) {
        SizeBand band = pickBand(filter.getSizeBand(), cells, null, type);
        return toRatio(type, band, RatioBasis.DONG, cells.get(type, band, SALE), cells.get(type, band, JEONSE));
    }

    private StatQuery toQuery(StatFilter filter) {
        return StatQuery.of(filter, filter.getPeriod(), settingProperties);
    }

    // 요청 구간, 없으면 primary 의 전세 최다 구간. primary 에 매매·전세가 하나도 없으면 fallback 에서 고른다
    private static SizeBand pickBand(SizeBand requested, Cells primary, Cells fallback, HouseType type) {
        if (requested != null) {
            return requested;
        }
        Cells source = primary.hasAny(type) || fallback == null ? primary : fallback;
        SizeBand best = SizeBand.values()[0];
        for (SizeBand band : SizeBand.values()) {
            long jeonse = source.get(type, band, JEONSE).count();
            long bestJeonse = source.get(type, best, JEONSE).count();
            if (jeonse > bestJeonse
                    || (jeonse == bestJeonse && source.get(type, band, SALE).count() > source.get(type, best, SALE).count())) {
                best = band;
            }
        }
        return best;
    }

    private JeonseRatio toRatio(HouseType type, SizeBand band, RatioBasis basis, Cell sale, Cell jeonse) {
        BigDecimal ratio = sale.median() == null || jeonse.median() == null || sale.median() == 0L
                ? null
                : BigDecimal.valueOf(jeonse.median()).divide(BigDecimal.valueOf(sale.median()), 2, RoundingMode.HALF_UP);
        int minSample = settingProperties.minSample();
        return JeonseRatio.builder()
                .houseType(type)
                .size(band)
                .ratio(ratio)
                .level(toLevel(ratio))
                .basis(basis)
                .saleCount(sale.count())
                .jeonseCount(jeonse.count())
                .sampleShortage(sale.count() < minSample || jeonse.count() < minSample)
                .build();
    }

    // 표시하는 값(소수 둘째 자리)으로 판정한다: caution 미만 normal, high 미만 caution, 그 이상 high
    private JeonseRatioLevel toLevel(BigDecimal ratio) {
        if (ratio == null) {
            return null;
        }
        SettingProperties.JeonseRatio criteria = settingProperties.jeonseRatio();
        if (ratio.compareTo(criteria.caution()) < 0) {
            return JeonseRatioLevel.NORMAL;
        }
        return ratio.compareTo(criteria.high()) < 0 ? JeonseRatioLevel.CAUTION : JeonseRatioLevel.HIGH;
    }

    private record Cell(Long median, long count) {
    }

    // (유형, 크기, sale/jeonse) → Cell
    private record Cells(Map<String, Cell> cells) {

        static final Cells EMPTY = new Cells(Map.of());

        static Cells of(List<RatioCellRow> rows) {
            return new Cells(rows.stream().collect(Collectors.toMap(
                    row -> key(row.getHouseType(), row.getSizeBand(), row.getKind()),
                    row -> new Cell(row.getMedian(), row.getCount() == null ? 0L : row.getCount()))));
        }

        static Map<String, Cells> groupBy(List<RatioCellRow> rows) {
            return rows.stream().collect(Collectors.groupingBy(RatioCellRow::getGroupKey,
                    Collectors.collectingAndThen(Collectors.toList(), Cells::of)));
        }

        Cell get(HouseType type, SizeBand band, String kind) {
            return cells.getOrDefault(key(type.name(), band.getCode(), kind), JeonseRatioService.EMPTY);
        }

        boolean hasAny(HouseType type) {
            return cells.keySet().stream().anyMatch(key -> key.startsWith(type.name() + "|"));
        }

        private static String key(String houseType, String sizeBand, String kind) {
            return houseType + "|" + sizeBand + "|" + kind;
        }
    }
}
