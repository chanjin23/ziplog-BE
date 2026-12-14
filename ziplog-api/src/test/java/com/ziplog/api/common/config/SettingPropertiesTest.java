package com.ziplog.api.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.common.config.SettingProperties.SizeBandSetting;
import com.ziplog.api.support.TestSettings;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SettingPropertiesTest {

    @Test
    @DisplayName("설정값 검증 : 성공 - 구간 코드로 경계 조회")
    void create_success() {
        // when
        SettingProperties settings = TestSettings.settings();

        // then
        assertThat(settings.sizeBand(SizeBand.R2).minArea()).isEqualByComparingTo("36");
        assertThat(settings.sizeBand(SizeBand.R2).maxArea()).isEqualByComparingTo("50");
    }

    @Test
    @DisplayName("설정값 검증 : 실패 - 크기 구간 경계가 끊김")
    void create_fail_sizeBandGap() {
        // given
        List<SizeBandSetting> bands = new ArrayList<>(TestSettings.sizeBands());
        bands.set(2, new SizeBandSetting(SizeBand.R2, "투룸", new BigDecimal("37"), new BigDecimal("50")));

        // when, then
        assertThatThrownBy(() -> TestSettings.settings(bands, TestSettings.depositBands()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("설정값 검증 : 실패 - 크기 구간 순서가 enum 과 다름")
    void create_fail_sizeBandOrder() {
        // given
        List<SizeBandSetting> bands = new ArrayList<>(TestSettings.sizeBands());
        bands.set(0, TestSettings.sizeBands().get(1));
        bands.set(1, TestSettings.sizeBands().get(0));

        // when, then
        assertThatThrownBy(() -> TestSettings.settings(bands, TestSettings.depositBands()))
                .isInstanceOf(IllegalStateException.class);
    }
}
