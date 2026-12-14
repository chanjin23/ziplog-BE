package com.ziplog.api.building.repository;

import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.entity.Trade;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 건물 개별 실거래 내역 (4.11): 매매 ∪ 전월세를 계약일 최신순으로. 해제 거래는 뺀다 (D8).
 * 거래 탭은 dealTypes(sale / jeonse / wolse) 목록으로 받아 SQL 모양을 고정한다 (D2)
 */
public interface BuildingTradeRepository extends Repository<Trade, Long> {

    String UNION = """
            SELECT t.trade_id AS id
                 , t.deal_date
                 , 'sale' AS deal_type
                 , CAST(t.floor AS integer) AS floor
                 , t.exclu_use_ar AS area
                 , t.deal_amount AS price
                 , CAST(NULL AS bigint) AS deposit
                 , CAST(NULL AS bigint) AS monthly_rent
                 , CAST(NULL AS varchar) AS contract_type
              FROM core.trade t
             WHERE t.building_id = :buildingId
               AND NOT t.is_canceled
               AND t.deal_date >= :#{#q.fromDate}
               AND t.deal_date < :#{#q.toDate}
               AND t.house_type IN (:#{#q.houseTypes})
               AND t.exclu_use_ar > :#{#q.minArea}
               AND t.exclu_use_ar <= :#{#q.maxArea}
               AND 'sale' IN (:dealTypes)
             UNION ALL
            SELECT r.rent_id
                 , r.deal_date
                 , CASE WHEN r.rent_type = 'JEONSE' THEN 'jeonse' ELSE 'wolse' END
                 , CAST(r.floor AS integer)
                 , r.exclu_use_ar
                 , CAST(NULL AS bigint)
                 , r.deposit
                 , r.monthly_rent
                 , r.contract_type
              FROM core.rent r
             WHERE r.building_id = :buildingId
               AND r.deal_date >= :#{#q.fromDate}
               AND r.deal_date < :#{#q.toDate}
               AND r.house_type IN (:#{#q.houseTypes})
               AND r.exclu_use_ar > :#{#q.minArea}
               AND r.exclu_use_ar <= :#{#q.maxArea}
               AND coalesce(r.contract_type, 'NEW') IN (:#{#q.contractTypes})
               AND CASE WHEN r.rent_type = 'JEONSE' THEN 'jeonse' ELSE 'wolse' END IN (:dealTypes)
            """;

    // 계약일 최신순. 같은 날은 최근 적재(id 큰) 순
    @Query(value = """
            SELECT x.deal_date AS dealDate
                 , x.deal_type AS dealType
                 , x.floor AS floor
                 , x.area AS area
                 , x.price AS price
                 , x.deposit AS deposit
                 , x.monthly_rent AS monthlyRent
                 , x.contract_type AS contractType
              FROM (
            """ + UNION + """
                   ) x
             ORDER BY x.deal_date DESC, x.id DESC, x.deal_type
             LIMIT :limit OFFSET :offset
            """, nativeQuery = true)
    List<BuildingTradeRow> findTrades(@Param("buildingId") Long buildingId
                                    , @Param("dealTypes") List<String> dealTypes
                                    , @Param("q") StatQuery q
                                    , @Param("limit") int limit
                                    , @Param("offset") long offset);

    @Query(value = "SELECT count(*) FROM (\n" + UNION + ") x", nativeQuery = true)
    long countTrades(@Param("buildingId") Long buildingId
                   , @Param("dealTypes") List<String> dealTypes
                   , @Param("q") StatQuery q);
}
