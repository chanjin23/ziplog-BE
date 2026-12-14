package com.ziplog.api.stat.repository;

/**
 * 집계 한 묶음 (kind = sale / jeonse / d1 / d2 / d3). 네이티브 쿼리 프로젝션
 */
public interface StatRow {

    String getKind();

    Long getMedian();

    Long getCount();
}
