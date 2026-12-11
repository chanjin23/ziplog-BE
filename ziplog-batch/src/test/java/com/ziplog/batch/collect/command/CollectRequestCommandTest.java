package com.ziplog.batch.collect.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ziplog.batch.collect.dto.CollectRequestCreateRequestDto;
import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import java.time.YearMonth;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CollectRequestCommandTest {

    @Test
    @DisplayName("실행 인자 해석 (종류·구 지정) : 성공")
    void parse_success() {
        // when
        CollectRequestCreateRequestDto dto = CollectRequestCommand.parse("apt_trade, RH_RENT:11680,11710:2024-01:2024-12", "재수집");

        // then
        assertThat(dto.source()).isEqualTo("MANUAL");
        assertThat(dto.dataTypes()).containsExactly("APT_TRADE", "RH_RENT");
        assertThat(dto.sggCds()).containsExactly("11680", "11710");
        assertThat(dto.fromYm()).isEqualTo(YearMonth.of(2024, 1));
        assertThat(dto.toYm()).isEqualTo(YearMonth.of(2024, 12));
        assertThat(dto.reason()).isEqualTo("재수집");
    }

    @Test
    @DisplayName("실행 인자 해석 (ALL) : 성공")
    void parse_success_all() {
        // when
        CollectRequestCreateRequestDto dto = CollectRequestCommand.parse("ALL:ALL:2023-12:2026-11", null);

        // then
        assertThat(dto.dataTypes()).hasSize(6);
        assertThat(dto.sggCds()).isEmpty();
    }

    @Test
    @DisplayName("실행 인자 형식 오류 : 실패")
    void parse_fail_format() {
        // when // then
        assertThatThrownBy(() -> CollectRequestCommand.parse("APT_TRADE:11680:202401", null))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
        assertThatThrownBy(() -> CollectRequestCommand.parse("APT_TRADE:11680:2024/01:2024-02", null))
                .isInstanceOf(GlobalException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_PARAMETER);
    }
}
