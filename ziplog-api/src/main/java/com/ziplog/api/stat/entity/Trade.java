package com.ziplog.api.stat.entity;

import com.ziplog.api.building.entity.Building;
import com.ziplog.api.common.code.HouseType;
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
 * 매매 거래 core.trade (읽기 전용). 집계는 네이티브 쿼리로 하고 엔티티는 스키마 검증·단건 조회용이다 (SDD-004 D2·D3)
 */
@Entity
@Immutable
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PROTECTED)
@Table(schema = "core", name = "trade")
public class Trade {

    @Id
    private Long tradeId;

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
    private Long dealAmount;        // 거래금액 (만원)
    private BigDecimal excluUseAr;  // 전용면적 (㎡)
    private Short floor;            // 층
    private Short buildYear;        // 건축년도
    private String dealingGbn;      // 거래유형 (중개거래 / 직거래)
    private Boolean isCanceled;     // 해제 여부 (true 는 모든 집계에서 뺀다, SDD-004 D8)
    private LocalDate cancelDate;   // 해제사유 발생일
    private String aptDong;         // 아파트 동
}
