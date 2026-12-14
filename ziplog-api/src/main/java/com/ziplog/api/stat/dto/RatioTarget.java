package com.ziplog.api.stat.dto;

import com.ziplog.api.common.code.HouseType;

/**
 * 건물 전세가율 계산 대상. stat 이 building 패키지를 모르도록 필요한 값만 받는다 (SDD-004 §3)
 *
 * @param buildingId 건물 ID
 * @param houseType  건물 유형
 * @param bjdCd      법정동코드 (매칭 실패면 null → 동 대체 없이 건물 기준)
 */
public record RatioTarget(Long buildingId, HouseType houseType, String bjdCd) {
}
