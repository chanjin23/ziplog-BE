package com.ziplog.api.budget.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 예산 추천 조건 (API.md 4.12). 거래 유형(deal)과 공통 필터는 FilterRequestDto 로 받는다. 생성자 바인딩
 */
@Getter
@AllArgsConstructor
public class BudgetSearchRequestDto {

    private Long maxPrice;          // 매매가 상한 (만원). deal=sale 이면 필수
    private Long maxDeposit;        // 보증금 상한 (만원). 전세·월세면 필수
    private Long maxRent;           // 월세 상한 (만원). deal=wolse 면 필수
    private String sort;            // count(기본) / low
    private Integer limit;          // 기본 50, 최대 100
}
