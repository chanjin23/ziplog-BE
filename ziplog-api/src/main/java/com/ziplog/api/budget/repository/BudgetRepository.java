package com.ziplog.api.budget.repository;

import com.ziplog.api.stat.dto.StatQuery;
import com.ziplog.api.stat.entity.Trade;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 예산 안 실거래 집계 (4.12, PRD F3). 한 번 훑어 GROUPING SETS 로 구별 건수, 동별 중위값·건수, 동 × 유형 건수를 함께 낸다.
 * 필터(유형·크기·기간·갱신)와 해제 제외는 다른 화면과 같고, 월세 보증금 구간(dep)은 쓰지 않는다 (예산이 보증금 상한)
 */
public interface BudgetRepository extends Repository<Trade, Long> {

    // 매매: deal_amount ≤ maxPrice, 중위값은 매매가
    @Query(value = """
            SELECT CASE WHEN GROUPING(t.bjd_cd) = 1 THEN 'gu'
                        WHEN GROUPING(t.house_type) = 1 THEN 'dong'
                        ELSE 'dongType' END AS level
                 , CASE WHEN GROUPING(t.bjd_cd) = 1 THEN t.sgg_cd ELSE t.bjd_cd END AS groupKey
                 , t.house_type AS houseType
                 , round(percentile_cont(0.5) WITHIN GROUP (ORDER BY t.deal_amount)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.trade t
             WHERE NOT t.is_canceled
               AND t.deal_date >= :#{#q.fromDate}
               AND t.deal_date < :#{#q.toDate}
               AND t.house_type IN (:#{#q.houseTypes})
               AND t.exclu_use_ar > :#{#q.minArea}
               AND t.exclu_use_ar <= :#{#q.maxArea}
               AND t.deal_amount <= :maxPrice
             GROUP BY GROUPING SETS ((t.sgg_cd), (t.bjd_cd), (t.bjd_cd, t.house_type))
            """, nativeQuery = true)
    List<BudgetRow> findSaleBudget(@Param("maxPrice") long maxPrice, @Param("q") StatQuery q);

    // 전세·월세: deposit ≤ maxDeposit, monthly_rent ≤ maxRent (전세는 maxRent 제한 없음). 중위값은 전세 보증금 / 월세
    @Query(value = """
            SELECT CASE WHEN GROUPING(r.bjd_cd) = 1 THEN 'gu'
                        WHEN GROUPING(r.house_type) = 1 THEN 'dong'
                        ELSE 'dongType' END AS level
                 , CASE WHEN GROUPING(r.bjd_cd) = 1 THEN r.sgg_cd ELSE r.bjd_cd END AS groupKey
                 , r.house_type AS houseType
                 , round(percentile_cont(0.5) WITHIN GROUP (
                        ORDER BY CASE WHEN r.rent_type = 'JEONSE' THEN r.deposit ELSE r.monthly_rent END)::numeric)::bigint AS median
                 , count(*) AS count
              FROM core.rent r
             WHERE r.rent_type = :rentType
               AND r.deal_date >= :#{#q.fromDate}
               AND r.deal_date < :#{#q.toDate}
               AND r.house_type IN (:#{#q.houseTypes})
               AND r.exclu_use_ar > :#{#q.minArea}
               AND r.exclu_use_ar <= :#{#q.maxArea}
               AND coalesce(r.contract_type, 'NEW') IN (:#{#q.contractTypes})
               AND r.deposit <= :maxDeposit
               AND r.monthly_rent <= :maxRent
             GROUP BY GROUPING SETS ((r.sgg_cd), (r.bjd_cd), (r.bjd_cd, r.house_type))
            """, nativeQuery = true)
    List<BudgetRow> findRentBudget(@Param("rentType") String rentType
                                 , @Param("maxDeposit") long maxDeposit
                                 , @Param("maxRent") long maxRent
                                 , @Param("q") StatQuery q);
}
