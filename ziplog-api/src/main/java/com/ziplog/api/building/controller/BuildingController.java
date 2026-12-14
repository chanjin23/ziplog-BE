package com.ziplog.api.building.controller;

import com.ziplog.api.building.dto.BuildingDetailResponseDto;
import com.ziplog.api.building.dto.BuildingListResponseDto;
import com.ziplog.api.building.dto.BuildingTradeResponseDto;
import com.ziplog.api.building.service.BuildingService;
import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.common.dto.PageRequestDto;
import com.ziplog.api.common.dto.PageResponse;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/buildings")
public class BuildingController {

    private final BuildingService buildingService;

    // 동의 건물 목록 조회 (4.8)
    @GetMapping
    public ResponseEntity<PageResponse<BuildingListResponseDto>> getBuildings(
            @RequestParam("bjdCd") String bjdCd,
            @RequestParam(value = "sort", required = false) String sort,
            @ModelAttribute FilterRequestDto filter,
            @ModelAttribute PageRequestDto page) {

        return ResponseEntity.ok(buildingService.getBuildings(bjdCd, sort, filter, page));
    }

    // 건물 상세 조회 (4.9)
    @GetMapping("/{buildingId}")
    public ResponseEntity<BuildingDetailResponseDto> getBuilding(
            @PathVariable("buildingId") Long buildingId,
            @ModelAttribute FilterRequestDto filter) {

        return ResponseEntity.ok(buildingService.getBuilding(buildingId, filter));
    }

    // 건물 월 부담액 추정 조회 (4.10)
    @GetMapping("/{buildingId}/monthly-costs")
    public ResponseEntity<MonthlyCostResponseDto> getMonthlyCosts(
            @PathVariable("buildingId") Long buildingId,
            @RequestParam(value = "rate", required = false) BigDecimal rate,
            @ModelAttribute FilterRequestDto filter) {

        return ResponseEntity.ok(buildingService.getMonthlyCosts(buildingId, rate, filter));
    }

    // 건물 개별 실거래 내역 조회 (4.11)
    @GetMapping("/{buildingId}/trades")
    public ResponseEntity<PageResponse<BuildingTradeResponseDto>> getTrades(
            @PathVariable("buildingId") Long buildingId,
            @RequestParam(value = "type", required = false) String type,
            @ModelAttribute FilterRequestDto filter,
            @ModelAttribute PageRequestDto page) {

        return ResponseEntity.ok(buildingService.getTrades(buildingId, type, filter, page));
    }
}
