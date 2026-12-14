package com.ziplog.api.building.service;

import com.ziplog.api.building.entity.Building;
import com.ziplog.api.building.repository.BuildingRepository;
import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 건물 존재 확인 (API.md §7 BUILDING-001)
 */
@Component
@RequiredArgsConstructor
public class BuildingValidate {

    private final BuildingRepository buildingRepository;

    // 법정동까지 함께 읽는다 (머리글)
    public Building validateBuilding(Long buildingId) {
        return buildingRepository.findWithLegalDongByBuildingId(buildingId)
                .orElseThrow(() -> new GlobalException(ErrorCode.BUILDING_NOT_FOUND_BY_ID));
    }
}
