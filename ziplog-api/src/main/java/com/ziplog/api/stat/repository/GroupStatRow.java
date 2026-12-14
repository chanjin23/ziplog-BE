package com.ziplog.api.stat.repository;

/**
 * 구·동별 집계 한 묶음 (groupKey = sgg_cd 또는 bjd_cd). 네이티브 쿼리 프로젝션
 */
public interface GroupStatRow {

    String getGroupKey();

    String getKind();

    Long getMedian();

    Long getCount();
}
