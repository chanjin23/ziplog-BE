package com.ziplog.api.stat.entity;

import com.ziplog.api.building.entity.Building;
import com.ziplog.api.common.code.ContractType;
import com.ziplog.api.common.code.HouseType;
import com.ziplog.api.common.code.RentType;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import java.time.LocalDate;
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
 * 전월세 거래 core.rent (읽기 전용). 집계는 네이티브 쿼리로 하고 엔티티는 스키마 검증·단건 조회용이다 (SDD-004 D2·D3)
 */
@Entity
@Immutable
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PROTECTED)
@Table(schema = "core", name = "rent")
public class Rent {

    @Id
    private Long rentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id")
    private Building building;

    @Enumerated(EnumType.STRING)
    private HouseType houseType;    // 주거 유형

    private String sggCd;           // 시군구코드 5자리
    private String umdNm;           // 법정동명
    private String bjdCd;           // 법정동코드 10자리 (매칭 실패면 null)
    private String dealYm;          // 계약년월 YYYYMM
    private LocalDate dealDate;     // 계약일

    @Enumerated(EnumType.STRING)
    private RentType rentType;      // 전세 / 월세

    private Long deposit;           // 보증금 (만원)
    private Long monthlyRent;       // 월세 (만원, 전세는 0)
    private BigDecimal excluUseAr;  // 전용면적 (㎡)
    private Short floor;            // 층
    private Short buildYear;        // 건축년도

    @Enumerated(EnumType.STRING)
    private ContractType contractType;  // 계약구분 (NULL 은 신규로 본다, SDD-004 D7)

    private String contractStartYm; // 계약기간 시작 YYYYMM
    private String contractEndYm;   // 계약기간 끝 YYYYMM
}
