package com.ziplog.api.stat.repository;

/**
 * 전세가율 계산 칸 하나: 단위(groupKey = bjd_cd 또는 building_id) × 유형 × 크기 구간 × 매매/전세. 네이티브 쿼리 프로젝션
 */
public interface RatioCellRow {

    String getGroupKey();

    String getHouseType();      // DB 코드 (APT / VILLA / OFFICETEL)

    String getSizeBand();       // r1 / r15 / r2 / r3

    String getKind();           // sale / jeonse

    Long getMedian();

    Long getCount();
}
