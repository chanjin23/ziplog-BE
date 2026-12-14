package com.ziplog.api.region.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 동 이름 검색 결과 한 건 (API.md 4.1)
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DongSearchResponseDto {

    private String sggCd;           // 시군구코드 5자리
    private String guName;          // 구 이름
    private String bjdCd;           // 법정동코드 10자리
    private String dongName;        // 동 이름
    private Long tradeCount;        // 최근 24개월 전체 거래 수
}
