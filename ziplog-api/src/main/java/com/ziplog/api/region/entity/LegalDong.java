package com.ziplog.api.region.entity;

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
 * 전국 법정동 마스터 core.legal_dong (읽기 전용, SDD-004 D3). 화면은 서울 활성 읍면동(level = UMD)만 쓴다
 */
@Entity
@Immutable
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PROTECTED)
@Table(schema = "core", name = "legal_dong")
public class LegalDong {

    @Id
    private String bjdCd;           // 법정동코드 10자리
    private String sidoCd;          // 시도코드 2자리 (생성 컬럼)
    private String sggCd;           // 시군구코드 5자리 (생성 컬럼)
    private String level;           // SIDO / SGG / UMD / RI (생성 컬럼)
    private String sidoNm;          // 시도명
    private String sggNm;           // 시군구명
    private String umdNm;           // 읍면동명
    private String riNm;            // 리명
    private Boolean isActive;       // 현재 유효 여부 (폐지 코드는 false)
}
