package com.ziplog.api.common.config;

import com.ziplog.api.common.code.DepositBand;
import com.ziplog.api.common.code.SizeBand;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 화면 설정값 (SDD-004 §6). application.yaml 의 ziplog.settings. 기동 시 구간 순서·연속성과 전세가율 기준을 검증한다
 */
@ConfigurationProperties("ziplog.settings")
public record SettingProperties(
        List<SizeBandSetting> sizeBands,        // 크기 구간 (SizeBand 순서)
        List<DepositBandSetting> depositBands,  // 월세 보증금 구간 (DepositBand 순서)
        JeonseRatio jeonseRatio,                // 전세가율 등급 기준
        BigDecimal defaultRate,                 // 월 부담액 기본 금리 (%)
        int minSample,                          // 표본 부족 기준
        int minSampleBuilding,                  // 건물 단위 전세가율 최소 표본
        BudgetDefaults budgetDefaults) {        // 예산 입력 기본값

    public SettingProperties {
        validateSizeBands(sizeBands);
        validateDepositBands(depositBands);
        if (jeonseRatio == null || jeonseRatio.caution().compareTo(jeonseRatio.high()) >= 0) {
            throw new IllegalStateException("ziplog.settings.jeonse-ratio 는 caution < high 여야 합니다");
        }
        if (defaultRate == null || minSample < 1 || minSampleBuilding < 1 || budgetDefaults == null) {
            throw new IllegalStateException("ziplog.settings 의 default-rate·min-sample·budget-defaults 를 확인하세요");
        }
        sizeBands = List.copyOf(sizeBands);
        depositBands = List.copyOf(depositBands);
    }

    public SizeBandSetting sizeBand(SizeBand code) {
        return sizeBands.get(code.ordinal());
    }

    public DepositBandSetting depositBand(DepositBand code) {
        return depositBands.get(code.ordinal());
    }

    // 하한 초과·상한 이하 (null 은 제한 없음)
    public record SizeBandSetting(
            SizeBand code,
            String label,
            BigDecimal minArea,                 // 전용면적 하한 (㎡, 초과)
            BigDecimal maxArea) {               // 전용면적 상한 (㎡, 이하)
    }

    public record DepositBandSetting(
            DepositBand code,
            String label,
            Long min,                           // 보증금 하한 (만원, 초과)
            Long max) {                         // 보증금 상한 (만원, 이하)
    }

    public record JeonseRatio(
            BigDecimal caution,                 // 이 값 이상이면 주의
            BigDecimal high) {                  // 이 값 이상이면 높음
    }

    public record BudgetDefaults(
            Long maxPrice,                      // 매매가 상한 (만원)
            Long jeonseMaxDeposit,              // 전세 보증금 상한 (만원)
            Long wolseMaxDeposit,               // 월세 보증금 상한 (만원)
            Long maxRent) {                     // 월세 상한 (만원)
    }

    private static void validateSizeBands(List<SizeBandSetting> bands) {
        SizeBand[] codes = SizeBand.values();
        if (bands == null || bands.size() != codes.length) {
            throw new IllegalStateException("ziplog.settings.size-bands 는 " + codes.length + "개여야 합니다");
        }
        for (int i = 0; i < codes.length; i++) {
            SizeBandSetting band = bands.get(i);
            BigDecimal previousMax = i == 0 ? null : bands.get(i - 1).maxArea();
            boolean last = i == codes.length - 1;
            if (band.code() != codes[i]
                    || !sameBound(band.minArea(), previousMax)
                    || (band.maxArea() == null) != last
                    || (band.minArea() != null && band.maxArea() != null && band.minArea().compareTo(band.maxArea()) >= 0)) {
                throw new IllegalStateException("ziplog.settings.size-bands 순서·경계가 잘못됐습니다: " + band);
            }
        }
    }

    private static void validateDepositBands(List<DepositBandSetting> bands) {
        DepositBand[] codes = DepositBand.values();
        if (bands == null || bands.size() != codes.length) {
            throw new IllegalStateException("ziplog.settings.deposit-bands 는 " + codes.length + "개여야 합니다");
        }
        for (int i = 0; i < codes.length; i++) {
            DepositBandSetting band = bands.get(i);
            Long previousMax = i == 0 ? null : bands.get(i - 1).max();
            boolean last = i == codes.length - 1;
            if (band.code() != codes[i]
                    || !java.util.Objects.equals(band.min(), previousMax)
                    || (band.max() == null) != last
                    || (band.min() != null && band.max() != null && band.min() >= band.max())) {
                throw new IllegalStateException("ziplog.settings.deposit-bands 순서·경계가 잘못됐습니다: " + band);
            }
        }
    }

    // 앞 구간 상한과 이번 구간 하한이 같아야 끊김이 없다 (첫 구간은 둘 다 null)
    private static boolean sameBound(BigDecimal min, BigDecimal previousMax) {
        if (min == null || previousMax == null) {
            return min == null && previousMax == null;
        }
        return min.compareTo(previousMax) == 0;
    }
}
