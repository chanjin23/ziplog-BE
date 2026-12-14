package com.ziplog.api.stat.repository;

import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.entity.Trade;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 전세가율 재료 (SDD-004 §5.5): 유형 × 크기 구간별 매매가·전세 보증금 중위값과 건수.
 * 크기 필터는 걸지 않고 구간별로 묶는다. 어느 구간으로 나눌지는 서비스가 고른다 (size=all 이면 전세 최다 구간, D10)
 */
public interface JeonseRatioRepository extends Repository<Trade, Long> {

    String SELECT_CELL = """
            SELECT x.group_key AS groupKey
                 , x.house_type AS houseType
                 , x.size_band AS sizeBand
                 , x.kind AS kind
                 , round(percentile_cont(0.5) WITHIN GROUP (ORDER BY x.amount)::numeric)::bigint AS median
                 , count(*) AS count
              FROM (
            """;

    String GROUP_CELL = """
                   ) x
             GROUP BY 1, 2, 3, 4
            """;

    String SALE = """
                    SELECT t.house_type
                         , CASE WHEN t.exclu_use_ar <= :#{#q.size1Max} THEN 'r1'
                                WHEN t.exclu_use_ar <= :#{#q.size2Max} THEN 'r15'
                                WHEN t.exclu_use_ar <= :#{#q.size3Max} THEN 'r2'
                                ELSE 'r3' END AS size_band
                         , 'sale' AS kind
                         , t.deal_amount AS amount
            """;

    String SALE_FILTER = """
                      FROM core.trade t
                     WHERE NOT t.is_canceled
                       AND t.deal_date >= :#{#q.fromDate}
                       AND t.deal_date < :#{#q.toDate}
                       AND t.house_type IN (:#{#q.houseTypes})
            """;

    String JEONSE = """
                    SELECT r.house_type
                         , CASE WHEN r.exclu_use_ar <= :#{#q.size1Max} THEN 'r1'
                                WHEN r.exclu_use_ar <= :#{#q.size2Max} THEN 'r15'
                                WHEN r.exclu_use_ar <= :#{#q.size3Max} THEN 'r2'
                                ELSE 'r3' END AS size_band
                         , 'jeonse' AS kind
                         , r.deposit AS amount
            """;

    String JEONSE_FILTER = """
                      FROM core.rent r
                     WHERE r.rent_type = 'JEONSE'
                       AND r.deal_date >= :#{#q.fromDate}
                       AND r.deal_date < :#{#q.toDate}
                       AND r.house_type IN (:#{#q.houseTypes})
                       AND coalesce(r.contract_type, 'NEW') IN (:#{#q.contractTypes})
            """;

    String UNION_ALL = """
                     UNION ALL
            """;

    // 동 × 유형 × 크기 (4.6, 건물 표본 부족 시 대체)
    @Query(value = SELECT_CELL
            + SALE + "                 , t.bjd_cd AS group_key\n" + SALE_FILTER + "                       AND t.bjd_cd = :bjdCd\n"
            + UNION_ALL
            + JEONSE + "                 , r.bjd_cd AS group_key\n" + JEONSE_FILTER + "                       AND r.bjd_cd = :bjdCd\n"
            + GROUP_CELL, nativeQuery = true)
    List<RatioCellRow> findDongCells(@Param("bjdCd") String bjdCd, @Param("q") StatQuery q);

    // 여러 동 × 유형 × 크기 (4.12 결과 동들)
    @Query(value = SELECT_CELL
            + SALE + "                 , t.bjd_cd AS group_key\n" + SALE_FILTER + "                       AND t.bjd_cd IN (:bjdCds)\n"
            + UNION_ALL
            + JEONSE + "                 , r.bjd_cd AS group_key\n" + JEONSE_FILTER + "                       AND r.bjd_cd IN (:bjdCds)\n"
            + GROUP_CELL, nativeQuery = true)
    List<RatioCellRow> findDongCellsIn(@Param("bjdCds") Collection<String> bjdCds, @Param("q") StatQuery q);

    // 건물 × 크기 (4.8·4.9). 건물마다 유형이 하나라 유형은 건물 유형 하나다
    @Query(value = SELECT_CELL
            + SALE + "                 , CAST(t.building_id AS varchar) AS group_key\n" + SALE_FILTER
            + "                       AND t.building_id IN (:buildingIds)\n"
            + UNION_ALL
            + JEONSE + "                 , CAST(r.building_id AS varchar) AS group_key\n" + JEONSE_FILTER
            + "                       AND r.building_id IN (:buildingIds)\n"
            + GROUP_CELL, nativeQuery = true)
    List<RatioCellRow> findBuildingCells(@Param("buildingIds") Collection<Long> buildingIds, @Param("q") StatQuery q);
}
