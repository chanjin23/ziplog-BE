package com.ziplog.api.building.entity;

import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.region.entity.LegalDong;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

/**
 * 건물 마스터 core.building (아파트·빌라·오피스텔 통합, 읽기 전용). 자연키 (house_type, sgg_cd, umd_nm, jibun, building_nm)
 */
@Entity
@Immutable
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PROTECTED)
@Table(schema = "core", name = "building")
public class Building {

    @Id
    private Long buildingId;

    @Enumerated(EnumType.STRING)
    private HouseType houseType;    // 주거 유형

    private String sggCd;           // 시군구코드 5자리
    private String umdNm;           // 법정동명 (API 원문)

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bjd_cd")
    private LegalDong legalDong;    // 법정동 (매칭 실패면 null)

    private String jibun;           // 지번
    private String buildingNm;      // 건물명
    private String aptSeq;          // 아파트 단지 일련번호 (아파트 전월세에서 보강)
    private Short buildYear;        // 건축년도
    private String roadNm;          // 도로명
    private String firstSeenYm;     // 처음 거래된 계약년월 YYYYMM
    private String lastSeenYm;      // 마지막 거래된 계약년월 YYYYMM
}
