package com.ziplog.api.stat.repository;

import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/**
 * 데이터 기준 시각 조회. raw.collect_job 은 엔티티가 없어 EntityManager 네이티브 쿼리로 읽는다 (SDD-004 D5)
 */
@Repository
@RequiredArgsConstructor
public class DataDateRepository {

    private final EntityManager entityManager;

    // core 에 마지막으로 반영된 시각 (반영된 수집이 없으면 empty)
    public Optional<OffsetDateTime> findLatestCoreAppliedAt() {
        Object latest = entityManager
                .createNativeQuery("SELECT max(core_applied_at) FROM raw.collect_job", OffsetDateTime.class)
                .getSingleResult();
        return Optional.ofNullable((OffsetDateTime) latest);
    }
}
