package com.ziplog.api.stat.repository;

import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.entity.Trade;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 매매가 중위값 집계 (SDD-004 §5.3). 해제 거래는 뺀다 (D8). 단위(서울·구·동·건물)마다 지역 조건만 다르고 나머지 SQL 은 같다
 */
public interface TradeStatRepository extends Repository<Trade, Long> {

    String STAT = """
            SELECT 'sale' AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (ORDER BY t.deal_amount)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.trade t
            """;

    String TREND = """
            SELECT 'sale' AS kind
                 , t.deal_ym AS ym
                 , round(percentile_cont(0.5) WITHIN GROUP (ORDER BY t.deal_amount)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.trade t
            """;

    String BY_GU = """
            SELECT t.sgg_cd AS groupKey
                 , 'sale' AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (ORDER BY t.deal_amount)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.trade t
            """;

    String BY_DONG = """
            SELECT t.bjd_cd AS groupKey
                 , 'sale' AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (ORDER BY t.deal_amount)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.trade t
            """;

    String BY_BUILDING = """
            SELECT CAST(t.building_id AS varchar) AS groupKey
                 , 'sale' AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (ORDER BY t.deal_amount)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.trade t
            """;

    String FILTER = """
             WHERE NOT t.is_canceled
               AND t.deal_date >= :#{#q.fromDate}
               AND t.deal_date < :#{#q.toDate}
               AND t.house_type IN (:#{#q.houseTypes})
               AND t.exclu_use_ar > :#{#q.minArea}
               AND t.exclu_use_ar <= :#{#q.maxArea}
            """;

    @Query(value = STAT + FILTER, nativeQuery = true)
    StatRow findSeoulStat(@Param("q") StatQuery q);

    @Query(value = STAT + FILTER + "   AND t.sgg_cd = :sggCd", nativeQuery = true)
    StatRow findGuStat(@Param("sggCd") String sggCd, @Param("q") StatQuery q);

    @Query(value = STAT + FILTER + "   AND t.bjd_cd = :bjdCd", nativeQuery = true)
    StatRow findDongStat(@Param("bjdCd") String bjdCd, @Param("q") StatQuery q);

    @Query(value = TREND + FILTER + "   AND t.sgg_cd = :sggCd\n GROUP BY t.deal_ym", nativeQuery = true)
    List<TrendRow> findGuTrend(@Param("sggCd") String sggCd, @Param("q") StatQuery q);

    @Query(value = TREND + FILTER + "   AND t.bjd_cd = :bjdCd\n GROUP BY t.deal_ym", nativeQuery = true)
    List<TrendRow> findDongTrend(@Param("bjdCd") String bjdCd, @Param("q") StatQuery q);

    @Query(value = BY_GU + FILTER + " GROUP BY t.sgg_cd", nativeQuery = true)
    List<GroupStatRow> findStatsGroupByGu(@Param("q") StatQuery q);

    @Query(value = BY_DONG + FILTER + "   AND t.bjd_cd IS NOT NULL\n GROUP BY t.bjd_cd", nativeQuery = true)
    List<GroupStatRow> findStatsGroupByDong(@Param("q") StatQuery q);

    @Query(value = BY_DONG + FILTER + "   AND t.sgg_cd = :sggCd\n   AND t.bjd_cd IS NOT NULL\n GROUP BY t.bjd_cd",
            nativeQuery = true)
    List<GroupStatRow> findStatsGroupByDongInGu(@Param("sggCd") String sggCd, @Param("q") StatQuery q);

    @Query(value = STAT + FILTER + "   AND t.building_id = :buildingId", nativeQuery = true)
    StatRow findBuildingStat(@Param("buildingId") Long buildingId, @Param("q") StatQuery q);

    @Query(value = TREND + FILTER + "   AND t.building_id = :buildingId\n GROUP BY t.deal_ym", nativeQuery = true)
    List<TrendRow> findBuildingTrend(@Param("buildingId") Long buildingId, @Param("q") StatQuery q);

    @Query(value = BY_BUILDING + FILTER + "   AND t.bjd_cd = :bjdCd\n GROUP BY t.building_id", nativeQuery = true)
    List<GroupStatRow> findStatsGroupByBuildingInDong(@Param("bjdCd") String bjdCd, @Param("q") StatQuery q);
}
