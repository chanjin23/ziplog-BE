package com.ziplog.api.support;

import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.SizeBand;
import com.ziplog.api.common.config.SettingProperties;
import com.ziplog.api.common.config.SettingProperties.BudgetDefaults;
import com.ziplog.api.common.config.SettingProperties.DepositBandSetting;
import com.ziplog.api.common.config.SettingProperties.JeonseRatio;
import com.ziplog.api.common.config.SettingProperties.SizeBandSetting;
import java.math.BigDecimal;
import java.util.List;

/**
 * 단위 테스트용 설정값 (application.yaml 기본값과 같다)
 */
public final class TestSettings {

    private TestSettings() {
    }

    public static List<SizeBandSetting> sizeBands() {
        return List.of(
                new SizeBandSetting(SizeBand.R1, "원룸", null, new BigDecimal("26")),
                new SizeBandSetting(SizeBand.R15, "1.5룸", new BigDecimal("26"), new BigDecimal("36")),
                new SizeBandSetting(SizeBand.R2, "투룸", new BigDecimal("36"), new BigDecimal("50")),
                new SizeBandSetting(SizeBand.R3, "쓰리룸 이상", new BigDecimal("50"), null));
    }

    public static List<DepositBandSetting> depositBands() {
        return List.of(
                new DepositBandSetting(DepositBand.D1, "1천만 이하", null, 1000L),
                new DepositBandSetting(DepositBand.D2, "1천~5천만", 1000L, 5000L),
                new DepositBandSetting(DepositBand.D3, "5천만 초과", 5000L, null));
    }

    public static SettingProperties settings() {
        return settings(sizeBands(), depositBands());
    }

    public static SettingProperties settings(List<SizeBandSetting> sizeBands, List<DepositBandSetting> depositBands) {
        return new SettingProperties(sizeBands, depositBands,
                new JeonseRatio(new BigDecimal("0.7"), new BigDecimal("0.8")),
                new BigDecimal("4.0"), 5, 3, new BudgetDefaults(60000L, 25000L, 3000L, 60L));
    }
}
