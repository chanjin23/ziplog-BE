package com.ziplog.batch.collect.dto;

import com.ziplog.batch.collect.client.MolitApiType;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

/**
 * 수집 단위 (api_type, 구, 계약년월). 1 단위 = raw.collect_job 1행
 */
public record CollectUnit(MolitApiType apiType, String lawdCd, YearMonth dealYm) {

    private static final DateTimeFormatter YYYYMM = DateTimeFormatter.ofPattern("yyyyMM");

    public String dealYmd() {
        return dealYm.format(YYYYMM);
    }

    @Override
    public String toString() {
        return apiType + " " + lawdCd + " " + dealYmd();
    }
}
