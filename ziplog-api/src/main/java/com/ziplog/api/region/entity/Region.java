package com.ziplog.api.region.entity;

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
 * 수집 대상 시군구 core.region (읽기 전용). 화면의 "서울 25개 구" 기준이다 (SDD-004 §4)
 */
@Entity
@Immutable
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PROTECTED)
@Table(schema = "core", name = "region")
public class Region {

    @Id
    private String sggCd;           // 시군구코드 5자리

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bjd_cd")
    private LegalDong legalDong;    // 시군구 단위 법정동 (sgg_cd || '00000', 생성 컬럼)

    private Boolean collectEnabled; // 정기 수집 대상 여부
}
