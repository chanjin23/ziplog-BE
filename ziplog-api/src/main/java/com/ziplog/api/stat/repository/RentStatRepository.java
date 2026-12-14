package com.ziplog.api.stat.repository;

import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.entity.Trade;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 전세 보증금·월세 중위값 집계 (SDD-004 §5.3). 한 쿼리가 kind 별로 묶는다:
 * 전세는 jeonse(보증금 중위값), 월세는 보증금 구간 d1 / d2 / d3 (월세 중위값). 구간 경계는 설정값이고 판정은 조회 시점에 한다 (D11)
 */
public interface RentStatRepository extends Repository<Trade, Long> {

    String STAT = """
            SELECT CASE WHEN r.rent_type = 'JEONSE' THEN 'jeonse'
                        WHEN r.deposit <= :#{#q.dep1Max} THEN 'd1'
                        WHEN r.deposit <= :#{#q.dep2Max} THEN 'd2'
                        ELSE 'd3' END AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (
                        ORDER BY CASE WHEN r.rent_type = 'JEONSE' THEN r.deposit ELSE r.monthly_rent END)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.rent r
            """;

    String TREND = """
            SELECT CASE WHEN r.rent_type = 'JEONSE' THEN 'jeonse'
                        WHEN r.deposit <= :#{#q.dep1Max} THEN 'd1'
                        WHEN r.deposit <= :#{#q.dep2Max} THEN 'd2'
                        ELSE 'd3' END AS kind
                 , r.deal_ym AS ym
                 , round(percentile_cont(0.5) WITHIN GROUP (
                        ORDER BY CASE WHEN r.rent_type = 'JEONSE' THEN r.deposit ELSE r.monthly_rent END)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.rent r
            """;

    String BY_GU = """
            SELECT r.sgg_cd AS groupKey
                 , CASE WHEN r.rent_type = 'JEONSE' THEN 'jeonse'
                        WHEN r.deposit <= :#{#q.dep1Max} THEN 'd1'
                        WHEN r.deposit <= :#{#q.dep2Max} THEN 'd2'
                        ELSE 'd3' END AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (
                        ORDER BY CASE WHEN r.rent_type = 'JEONSE' THEN r.deposit ELSE r.monthly_rent END)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.rent r
            """;

    String BY_DONG = """
            SELECT r.bjd_cd AS groupKey
                 , CASE WHEN r.rent_type = 'JEONSE' THEN 'jeonse'
                        WHEN r.deposit <= :#{#q.dep1Max} THEN 'd1'
                        WHEN r.deposit <= :#{#q.dep2Max} THEN 'd2'
                        ELSE 'd3' END AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (
                        ORDER BY CASE WHEN r.rent_type = 'JEONSE' THEN r.deposit ELSE r.monthly_rent END)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.rent r
            """;

    String BY_BUILDING = """
            SELECT CAST(r.building_id AS varchar) AS groupKey
                 , CASE WHEN r.rent_type = 'JEONSE' THEN 'jeonse'
                        WHEN r.deposit <= :#{#q.dep1Max} THEN 'd1'
                        WHEN r.deposit <= :#{#q.dep2Max} THEN 'd2'
                        ELSE 'd3' END AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (
                        ORDER BY CASE WHEN r.rent_type = 'JEONSE' THEN r.deposit ELSE r.monthly_rent END)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.rent r
            """;

    // 월 부담액 = 월세 + 보증금 × 금리(%) ÷ 100 ÷ 12 를 거래마다 계산한 뒤 중위값 (§5.5). 전세는 월세 0
    String COST = """
            SELECT CASE WHEN r.rent_type = 'JEONSE' THEN 'jeonse'
                        WHEN r.deposit <= :#{#q.dep1Max} THEN 'd1'
                        WHEN r.deposit <= :#{#q.dep2Max} THEN 'd2'
                        ELSE 'd3' END AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (
                        ORDER BY r.monthly_rent + r.deposit * CAST(:rate AS numeric) / 1200)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.rent r
            """;

    // 월세 기본 구간 판정용: 중위값 없이 구간별 건수만 (§5.4)
    String WOLSE_COUNT = """
            SELECT CASE WHEN r.deposit <= :#{#q.dep1Max} THEN 'd1'
                        WHEN r.deposit <= :#{#q.dep2Max} THEN 'd2'
                        ELSE 'd3' END AS kind
                 , CAST(NULL AS bigint) AS median
                 , count(*) AS count
              FROM core.rent r
            """;

    String FILTER = """
             WHERE r.deal_date >= :#{#q.fromDate}
               AND r.deal_date < :#{#q.toDate}
               AND r.house_type IN (:#{#q.houseTypes})
               AND r.exclu_use_ar > :#{#q.minArea}
               AND r.exclu_use_ar <= :#{#q.maxArea}
               AND coalesce(r.contract_type, 'NEW') IN (:#{#q.contractTypes})
            """;

    @Query(value = STAT + FILTER + " GROUP BY 1", nativeQuery = true)
    List<StatRow> findSeoulStats(@Param("q") StatQuery q);

    @Query(value = STAT + FILTER + "   AND r.sgg_cd = :sggCd\n GROUP BY 1", nativeQuery = true)
    List<StatRow> findGuStats(@Param("sggCd") String sggCd, @Param("q") StatQuery q);

    @Query(value = STAT + FILTER + "   AND r.bjd_cd = :bjdCd\n GROUP BY 1", nativeQuery = true)
    List<StatRow> findDongStats(@Param("bjdCd") String bjdCd, @Param("q") StatQuery q);

    @Query(value = TREND + FILTER + "   AND r.sgg_cd = :sggCd\n GROUP BY 1, 2", nativeQuery = true)
    List<TrendRow> findGuTrend(@Param("sggCd") String sggCd, @Param("q") StatQuery q);

    @Query(value = TREND + FILTER + "   AND r.bjd_cd = :bjdCd\n GROUP BY 1, 2", nativeQuery = true)
    List<TrendRow> findDongTrend(@Param("bjdCd") String bjdCd, @Param("q") StatQuery q);

    @Query(value = BY_GU + FILTER + " GROUP BY 1, 2", nativeQuery = true)
    List<GroupStatRow> findStatsGroupByGu(@Param("q") StatQuery q);

    @Query(value = BY_DONG + FILTER + "   AND r.bjd_cd IS NOT NULL\n GROUP BY 1, 2", nativeQuery = true)
    List<GroupStatRow> findStatsGroupByDong(@Param("q") StatQuery q);

    @Query(value = BY_DONG + FILTER + "   AND r.sgg_cd = :sggCd\n   AND r.bjd_cd IS NOT NULL\n GROUP BY 1, 2",
            nativeQuery = true)
    List<GroupStatRow> findStatsGroupByDongInGu(@Param("sggCd") String sggCd, @Param("q") StatQuery q);

    @Query(value = WOLSE_COUNT + FILTER + "   AND r.rent_type = 'WOLSE'\n GROUP BY 1", nativeQuery = true)
    List<StatRow> findSeoulWolseCounts(@Param("q") StatQuery q);

    @Query(value = STAT + FILTER + "   AND r.building_id = :buildingId\n GROUP BY 1", nativeQuery = true)
    List<StatRow> findBuildingStats(@Param("buildingId") Long buildingId, @Param("q") StatQuery q);

    @Query(value = TREND + FILTER + "   AND r.building_id = :buildingId\n GROUP BY 1, 2", nativeQuery = true)
    List<TrendRow> findBuildingTrend(@Param("buildingId") Long buildingId, @Param("q") StatQuery q);

    @Query(value = BY_BUILDING + FILTER + "   AND r.bjd_cd = :bjdCd\n GROUP BY 1, 2", nativeQuery = true)
    List<GroupStatRow> findStatsGroupByBuildingInDong(@Param("bjdCd") String bjdCd, @Param("q") StatQuery q);

    @Query(value = COST + FILTER + "   AND r.bjd_cd = :bjdCd\n GROUP BY 1", nativeQuery = true)
    List<StatRow> findDongCosts(@Param("bjdCd") String bjdCd, @Param("rate") BigDecimal rate, @Param("q") StatQuery q);

    @Query(value = COST + FILTER + "   AND r.building_id = :buildingId\n GROUP BY 1", nativeQuery = true)
    List<StatRow> findBuildingCosts(@Param("buildingId") Long buildingId, @Param("rate") BigDecimal rate,
            @Param("q") StatQuery q);
}
