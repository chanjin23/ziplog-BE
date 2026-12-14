package com.ziplog.api.building.repository;

import com.ziplog.api.building.entity.Building;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BuildingRepository extends JpaRepository<Building, Long> {

    // 건물 + 법정동 (머리글의 구·동 이름)
    @EntityGraph(attributePaths = "legalDong")
    Optional<Building> findWithLegalDongByBuildingId(Long buildingId);

    // 목록 페이지의 건물들
    List<Building> findAllByBuildingIdIn(Collection<Long> buildingIds);

    // 거래된 전용면적 (중복 제거, 오름차순). 해제 거래는 뺀다
    @Query(value = """
            SELECT t.exclu_use_ar
              FROM core.trade t
             WHERE t.building_id = :buildingId
               AND t.deal_date >= :fromDate
               AND t.deal_date < :toDate
               AND NOT t.is_canceled
             UNION
            SELECT r.exclu_use_ar
              FROM core.rent r
             WHERE r.building_id = :buildingId
               AND r.deal_date >= :fromDate
               AND r.deal_date < :toDate
             ORDER BY 1
            """, nativeQuery = true)
    List<BigDecimal> findAreas(@Param("buildingId") Long buildingId
                             , @Param("fromDate") LocalDate fromDate
                             , @Param("toDate") LocalDate toDate);
}
