package com.ziplog.api.stat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.ziplog.api.common.config.SettingConfig;
import com.ziplog.api.stat.dto.DataBaseline;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.repository.DataDateRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PeriodServiceTest {

    @Mock
    private DataDateRepository dataDateRepository;

    private PeriodService periodService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-14T00:00:00Z"), SettingConfig.KST);
        periodService = new PeriodService(dataDateRepository, clock);
    }

    @Test
    @DisplayName("기준일 조회 : 성공 - UTC 시각을 KST 날짜로 바꾸고 그 전달까지 집계")
    void getBaseline_success_kstDate() {
        // given: KST 2026-12-01 01:00
        given(dataDateRepository.findLatestCoreAppliedAt())
                .willReturn(Optional.of(OffsetDateTime.parse("2026-11-30T16:00:00Z")));

        // when
        DataBaseline baseline = periodService.getBaseline();

        // then
        assertThat(baseline.getDataDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(baseline.getPeriodEndYm()).isEqualTo(YearMonth.of(2026, 11));
    }

    @Test
    @DisplayName("기준일 조회 : 성공 - 반영 이력이 없으면 기준일 null, 오늘 기준 전달까지")
    void getBaseline_success_noData() {
        // given
        given(dataDateRepository.findLatestCoreAppliedAt()).willReturn(Optional.empty());

        // when
        DataBaseline baseline = periodService.getBaseline();

        // then
        assertThat(baseline.getDataDate()).isNull();
        assertThat(baseline.getPeriodEndYm()).isEqualTo(YearMonth.of(2026, 11));
    }

    @Test
    @DisplayName("집계 기간 계산 : 성공 - 끝 달에서 거꾸로 센다")
    void getPeriod_success() {
        // given
        DataBaseline baseline = new DataBaseline(LocalDate.of(2026, 12, 1), YearMonth.of(2026, 11));

        // when
        Period period = periodService.getPeriod(baseline, 12);
        Period trend = periodService.getTrendPeriod(baseline);

        // then
        assertThat(period.getFrom()).isEqualTo(YearMonth.of(2025, 12));
        assertThat(period.getTo()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(period.fromDate()).isEqualTo(LocalDate.of(2025, 12, 1));
        assertThat(period.toDateExclusive()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(trend.getMonths()).isEqualTo(24);
        assertThat(trend.getFrom()).isEqualTo(YearMonth.of(2024, 12));
    }
}
