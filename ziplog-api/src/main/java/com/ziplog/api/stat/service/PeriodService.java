package com.ziplog.api.stat.service;

import com.ziplog.api.common.config.SettingConfig;
import com.ziplog.api.stat.dto.DataBaseline;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.repository.DataDateRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 데이터 기준일과 집계 기간 계산 (SDD-004 D5·§5.1). 캐시가 없으므로 기준일은 요청마다 한 번 읽는다 (D4)
 */
@Service
@RequiredArgsConstructor
public class PeriodService {

    public static final int TREND_MONTHS = 24;

    private final DataDateRepository dataDateRepository;
    private final Clock clock;

    // 기준일·집계 마지막 달. 반영 이력이 없으면 오늘(KST) 기준 전달까지
    @Transactional(readOnly = true)
    public DataBaseline getBaseline() {
        LocalDate dataDate = dataDateRepository.findLatestCoreAppliedAt()
                .map(appliedAt -> appliedAt.atZoneSameInstant(SettingConfig.KST).toLocalDate())
                .orElse(null);
        LocalDate basis = dataDate != null ? dataDate : LocalDate.now(clock);
        return new DataBaseline(dataDate, YearMonth.from(basis).minusMonths(1));
    }

    // periodEndYm 에서 거꾸로 months 개월
    public Period getPeriod(DataBaseline baseline, int months) {
        YearMonth to = baseline.getPeriodEndYm();
        return new Period(months, to.minusMonths(months - 1L), to);
    }

    // 추이·최근 거래 수 기간 (24개월)
    public Period getTrendPeriod(DataBaseline baseline) {
        return getPeriod(baseline, TREND_MONTHS);
    }
}
