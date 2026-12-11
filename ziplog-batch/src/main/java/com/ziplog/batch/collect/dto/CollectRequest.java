package com.ziplog.batch.collect.dto;

import com.ziplog.batch.collect.client.MolitApiType;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * raw.collect_request 한 행
 */
public record CollectRequest(
        long collectRequestId,
        String source,                  // MANUAL / SCHEDULED
        String status,                  // PENDING / RUNNING / DONE / FAILED
        List<MolitApiType> dataTypes,
        List<String> sggCds,
        YearMonth fromYm,
        YearMonth toYm,
        int unitCount) {

    /**
     * 단위 펼치기 (SDD-003 §5.2): 종류(enum 순서) → 구(오름차순) → 월(오래된 달부터)
     */
    public List<CollectUnit> toUnits() {
        List<CollectUnit> units = new ArrayList<>();
        List<MolitApiType> types = dataTypes.stream().sorted().toList();
        List<String> sggs = sggCds.stream().sorted().toList();
        for (MolitApiType type : types) {
            for (String sgg : sggs) {
                for (YearMonth ym = fromYm; !ym.isAfter(toYm); ym = ym.plusMonths(1)) {
                    units.add(new CollectUnit(type, sgg, ym));
                }
            }
        }
        return units;
    }
}
