package com.ziplog.api.stat.repository;

import com.ziplog.api.stat.entity.Trade;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 머리글용 거래 수·건물 수 (필터 무관, 최근 24개월). 매매 해제 거래는 뺀다 (D8)
 */
public interface ActivityRepository extends Repository<Trade, Long> {

    // 구 전체 거래 수 (매매 + 전월세)
    @Query(value = """
            SELECT (SELECT count(*)
                      FROM core.trade t
                     WHERE t.sgg_cd = :sggCd
                       AND t.deal_date >= :fromDate
                       AND t.deal_date < :toDate
                       AND NOT t.is_canceled)
                 + (SELECT count(*)
                      FROM core.rent r
                     WHERE r.sgg_cd = :sggCd
                       AND r.deal_date >= :fromDate
                       AND r.deal_date < :toDate)
            """, nativeQuery = true)
    long countDealsByGu(@Param("sggCd") String sggCd
                      , @Param("fromDate") LocalDate fromDate
                      , @Param("toDate") LocalDate toDate);

    // 동 전체 거래 수 (매매 + 전월세)
    @Query(value = """
            SELECT (SELECT count(*)
                      FROM core.trade t
                     WHERE t.bjd_cd = :bjdCd
                       AND t.deal_date >= :fromDate
                       AND t.deal_date < :toDate
                       AND NOT t.is_canceled)
                 + (SELECT count(*)
                      FROM core.rent r
                     WHERE r.bjd_cd = :bjdCd
                       AND r.deal_date >= :fromDate
                       AND r.deal_date < :toDate)
            """, nativeQuery = true)
    long countDealsByDong(@Param("bjdCd") String bjdCd
                        , @Param("fromDate") LocalDate fromDate
                        , @Param("toDate") LocalDate toDate);

    // 동에서 거래가 있는 건물 수
    @Query(value = """
            SELECT count(*)
              FROM (
                    SELECT t.building_id
                      FROM core.trade t
                     WHERE t.bjd_cd = :bjdCd
                       AND t.deal_date >= :fromDate
                       AND t.deal_date < :toDate
                       AND NOT t.is_canceled
                     UNION
                    SELECT r.building_id
                      FROM core.rent r
                     WHERE r.bjd_cd = :bjdCd
                       AND r.deal_date >= :fromDate
                       AND r.deal_date < :toDate
                   ) b
            """, nativeQuery = true)
    long countBuildingsByDong(@Param("bjdCd") String bjdCd
                            , @Param("fromDate") LocalDate fromDate
                            , @Param("toDate") LocalDate toDate);

    // 건물 전체 거래 수 (매매 + 전월세)
    @Query(value = """
            SELECT (SELECT count(*)
                      FROM core.trade t
                     WHERE t.building_id = :buildingId
                       AND t.deal_date >= :fromDate
                       AND t.deal_date < :toDate
                       AND NOT t.is_canceled)
                 + (SELECT count(*)
                      FROM core.rent r
                     WHERE r.building_id = :buildingId
                       AND r.deal_date >= :fromDate
                       AND r.deal_date < :toDate)
            """, nativeQuery = true)
    long countDealsByBuilding(@Param("buildingId") Long buildingId
                            , @Param("fromDate") LocalDate fromDate
                            , @Param("toDate") LocalDate toDate);
}
