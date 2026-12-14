package com.ziplog.api.building.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 건물 거래 내역 한 줄 (4.11). 매매·전월세를 한 모양으로 합친 네이티브 쿼리 프로젝션
 */
public interface BuildingTradeRow {

    LocalDate getDealDate();

    String getDealType();       // sale / jeonse / wolse

    Integer getFloor();

    BigDecimal getArea();

    Long getPrice();            // 매매만

    Long getDeposit();          // 전월세만

    Long getMonthlyRent();      // 전월세만

    String getContractType();   // DB 코드 NEW / RENEWAL, 매매·원천 빈 값은 null
}
