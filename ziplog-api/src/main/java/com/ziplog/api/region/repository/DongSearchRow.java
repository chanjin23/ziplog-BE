package com.ziplog.api.region.repository;

/**
 * 동 검색 결과 행 (네이티브 쿼리 프로젝션)
 */
public interface DongSearchRow {

    String getSggCd();

    String getGuName();

    String getBjdCd();

    String getDongName();

    Long getTradeCount();
}
