package com.ziplog.api.region.repository;

import com.ziplog.api.region.entity.Region;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegionRepository extends JpaRepository<Region, String> {

    // 서울 25개 구 (이름은 시군구 단위 법정동에서)
    @EntityGraph(attributePaths = "legalDong")
    List<Region> findAllByOrderBySggCdAsc();
}
