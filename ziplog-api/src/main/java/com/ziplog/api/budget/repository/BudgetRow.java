package com.ziplog.api.budget.repository;

/**
 * 예산 안 거래 집계 한 줄 (4.12). level 별로 groupKey 가 다르다:
 * gu = sgg_cd, dong = bjd_cd, dongType = bjd_cd (+ houseType). 네이티브 쿼리 프로젝션
 */
public interface BudgetRow {

    String getLevel();          // gu / dong / dongType

    String getGroupKey();       // sgg_cd 또는 bjd_cd (법정동 매칭 실패 거래의 dong 줄은 null)

    String getHouseType();      // dongType 만 (DB 코드)

    Long getMedian();

    Long getCount();
}
