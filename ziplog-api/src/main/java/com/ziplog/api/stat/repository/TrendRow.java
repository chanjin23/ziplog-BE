package com.ziplog.api.stat.repository;

/**
 * 월별 집계 한 묶음 (ym = YYYYMM). 네이티브 쿼리 프로젝션
 */
public interface TrendRow {

    String getKind();

    String getYm();

    Long getMedian();

    Long getCount();
}
