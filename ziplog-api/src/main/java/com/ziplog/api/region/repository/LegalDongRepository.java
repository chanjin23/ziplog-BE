package com.ziplog.api.region.repository;

import com.ziplog.api.region.entity.LegalDong;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LegalDongRepository extends JpaRepository<LegalDong, String> {

    // 동 이름 검색 (4.1): 서울 활성 법정동 중 "{구} {동}" 부분 일치, 기간 안 거래 수(매매 해제 제외 + 전월세) 많은 순
    @Query(value = """
            SELECT ld.sgg_cd AS sggCd
                 , ld.sgg_nm AS guName
                 , ld.bjd_cd AS bjdCd
                 , ld.umd_nm AS dongName
                 , (SELECT count(*)
                      FROM core.trade t
                     WHERE t.bjd_cd = ld.bjd_cd
                       AND t.deal_date >= :fromDate
                       AND t.deal_date < :toDateExclusive
                       AND NOT t.is_canceled)
                 + (SELECT count(*)
                      FROM core.rent r
                     WHERE r.bjd_cd = ld.bjd_cd
                       AND r.deal_date >= :fromDate
                       AND r.deal_date < :toDateExclusive) AS tradeCount
              FROM core.legal_dong ld
              JOIN core.region rg
                ON rg.sgg_cd = ld.sgg_cd
             WHERE ld.level = 'UMD'
               AND ld.is_active
               AND strpos(ld.sgg_nm || ' ' || ld.umd_nm, :q) > 0
             ORDER BY tradeCount DESC, ld.bjd_cd
             LIMIT :limit
            """, nativeQuery = true)
    List<DongSearchRow> searchDongs(@Param("q") String q
                                  , @Param("fromDate") LocalDate fromDate
                                  , @Param("toDateExclusive") LocalDate toDateExclusive
                                  , @Param("limit") int limit);

    // 구의 활성 법정동 (읍면동 단위)
    List<LegalDong> findBySggCdAndLevelAndIsActiveTrueOrderByBjdCdAsc(String sggCd, String level);

    long countBySggCdAndLevelAndIsActiveTrue(String sggCd, String level);

    // 서울(core.region 에 있는 구) 활성 법정동 전체
    @Query("""
            SELECT ld
              FROM LegalDong ld
             WHERE ld.level = 'UMD'
               AND ld.isActive = true
               AND ld.sggCd IN (SELECT rg.sggCd FROM Region rg)
             ORDER BY ld.bjdCd
            """)
    List<LegalDong> findSeoulActiveDongs();
}
