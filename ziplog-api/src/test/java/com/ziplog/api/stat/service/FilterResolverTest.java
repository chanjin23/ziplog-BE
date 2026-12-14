package com.ziplog.api.stat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.DealType;
import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.stat.dto.DataBaseline;
import com.ziplog.api.stat.dto.StatFilter;
import com.ziplog.api.stat.repository.DataDateRepository;
import com.ziplog.api.support.TestSettings;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FilterResolverTest {

    private static final DataBaseline BASELINE = new DataBaseline(LocalDate.of(2026, 12, 1), YearMonth.of(2026, 11));

    @Mock
    private DataDateRepository dataDateRepository;

    private FilterResolver filterResolver;

    @BeforeEach
    void setUp() {
        PeriodService periodService = new PeriodService(dataDateRepository, Clock.systemUTC());
        filterResolver = new FilterResolver(TestSettings.settings(), periodService);
    }

    @Test
    @DisplayName("필터 해석 : 성공 - 아무것도 없으면 기본값")
    void resolve_success_defaults() {
        // when
        StatFilter filter = filterResolver.resolve(request(null, null, null, null, null, null), BASELINE);

        // then
        assertThat(filter.getHouseTypes()).containsExactly(HouseType.APT, HouseType.VILLA, HouseType.OFFICETEL);
        assertThat(filter.getSizeBand()).isNull();
        assertThat(filter.getMinArea()).isEqualByComparingTo("-1");
        assertThat(filter.getMaxArea()).isEqualByComparingTo("99999");
        assertThat(filter.getPeriod().getMonths()).isEqualTo(12);
        assertThat(filter.getPeriod().getFrom()).isEqualTo(YearMonth.of(2025, 12));
        assertThat(filter.getTrendPeriod().getFrom()).isEqualTo(YearMonth.of(2024, 12));
        assertThat(filter.contractTypeCodes()).containsExactly("NEW");
        assertThat(filter.getDealType()).isEqualTo(DealType.JEONSE);
        assertThat(filter.getDepositBand()).isNull();
    }

    @Test
    @DisplayName("필터 해석 : 성공 - 값 지정")
    void resolve_success_values() {
        // when
        StatFilter filter = filterResolver.resolve(request("villa,officetel", "r2", "6", "1", "wolse", "d2"), BASELINE);

        // then
        assertThat(filter.houseTypeCodes()).containsExactly("VILLA", "OFFICETEL");
        assertThat(filter.getSizeBand()).isEqualTo(SizeBand.R2);
        assertThat(filter.getMinArea()).isEqualByComparingTo("36");
        assertThat(filter.getMaxArea()).isEqualByComparingTo("50");
        assertThat(filter.getPeriod().getFrom()).isEqualTo(YearMonth.of(2026, 6));
        assertThat(filter.getContractTypes()).containsExactly(ContractType.NEW, ContractType.RENEWAL);
        assertThat(filter.getDealType()).isEqualTo(DealType.WOLSE);
        assertThat(filter.getDepositBand()).isEqualTo(DepositBand.D2);
    }

    @Test
    @DisplayName("필터 해석 : 성공 - 첫·끝 크기 구간의 빈 경계는 제한 없음 값으로")
    void resolve_success_openBounds() {
        // when
        StatFilter r1 = filterResolver.resolve(request(null, "r1", null, null, null, null), BASELINE);
        StatFilter r3 = filterResolver.resolve(request(null, "r3", null, null, null, null), BASELINE);

        // then
        assertThat(r1.getMinArea()).isEqualByComparingTo("-1");
        assertThat(r1.getMaxArea()).isEqualByComparingTo("26");
        assertThat(r3.getMinArea()).isEqualByComparingTo("50");
        assertThat(r3.getMaxArea()).isEqualByComparingTo("99999");
    }

    @Test
    @DisplayName("필터 해석 : 성공 - house 의 모르는 값은 무시, 남는 값이 없으면 전체")
    void resolve_success_unknownHouse() {
        // when
        StatFilter some = filterResolver.resolve(request("apt,castle", null, null, null, null, null), BASELINE);
        StatFilter none = filterResolver.resolve(request("castle", null, null, null, null, null), BASELINE);

        // then
        assertThat(some.getHouseTypes()).containsExactly(HouseType.APT);
        assertThat(none.getHouseTypes()).hasSize(3);
    }

    @ParameterizedTest
    @CsvSource(value = {"r9,,,", ",3,,", ",abc,,", ",,rent,", ",,,d9"})
    @DisplayName("필터 해석 : 실패 - 허용 값 밖")
    void resolve_fail_invalidValue(String size, String period, String deal, String dep) {
        // when, then
        assertThatThrownBy(() -> filterResolver.resolve(request(null, size, period, null, deal, dep), BASELINE))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
    }

    private static FilterRequestDto request(String house, String size, String period, String renew, String deal,
            String dep) {
        return new FilterRequestDto(house, size, period, renew, deal, dep);
    }
}
