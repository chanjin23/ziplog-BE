package com.ziplog.api.region.controller;

import com.ziplog.api.common.dto.FilterRequestDto;
import com.ziplog.api.region.dto.DongDetailResponseDto;
import com.ziplog.api.region.dto.DongListResponseDto;
import com.ziplog.api.region.dto.DongSearchResponseDto;
import com.ziplog.api.region.dto.GuDetailResponseDto;
import com.ziplog.api.region.dto.GuListResponseDto;
import com.ziplog.api.region.dto.SeoulSummaryResponseDto;
import com.ziplog.api.region.service.RegionService;
import com.ziplog.api.stat.dto.MonthlyCostResponseDto;
import java.math.BigDecimal;
import java.util.List;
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
@RequestMapping("/api/regions")
public class RegionController {

    private final RegionService regionService;

    // 동 이름 검색 (4.1)
    @GetMapping("/search")
    public ResponseEntity<List<DongSearchResponseDto>> searchDongs(
            @RequestParam("q") String q,
            @RequestParam(value = "limit", defaultValue = "8") int limit) {

        return ResponseEntity.ok(regionService.searchDongs(q, limit));
    }

    // 서울 전체 요약 조회 (4.2)
    @GetMapping("/seoul")
    public ResponseEntity<SeoulSummaryResponseDto> getSeoulSummary(@ModelAttribute FilterRequestDto filter) {
        return ResponseEntity.ok(regionService.getSeoulSummary(filter));
    }

    // 구별 지표 목록 조회 (4.3)
    @GetMapping("/gus")
    public ResponseEntity<GuListResponseDto> getGus(@ModelAttribute FilterRequestDto filter) {
        return ResponseEntity.ok(regionService.getGus(filter));
    }

    // 구 상세 조회 (4.4)
    @GetMapping("/gus/{sggCd}")
    public ResponseEntity<GuDetailResponseDto> getGu(
            @PathVariable("sggCd") String sggCd,
            @ModelAttribute FilterRequestDto filter) {

        return ResponseEntity.ok(regionService.getGu(sggCd, filter));
    }

    // 동별 지표 목록 조회 (4.5)
    @GetMapping("/dongs")
    public ResponseEntity<DongListResponseDto> getDongs(
            @RequestParam(value = "sggCd", required = false) String sggCd,
            @RequestParam(value = "minCount", defaultValue = "0") int minCount,
            @RequestParam(value = "sort", required = false) String sort,
            @RequestParam(value = "limit", required = false) Integer limit,
            @ModelAttribute FilterRequestDto filter) {

        return ResponseEntity.ok(regionService.getDongs(sggCd, minCount, sort, limit, filter));
    }

    // 동 상세 조회 (4.6)
    @GetMapping("/dongs/{bjdCd}")
    public ResponseEntity<DongDetailResponseDto> getDong(
            @PathVariable("bjdCd") String bjdCd,
            @ModelAttribute FilterRequestDto filter) {

        return ResponseEntity.ok(regionService.getDong(bjdCd, filter));
    }

    // 동 월 부담액 추정 조회 (4.7)
    @GetMapping("/dongs/{bjdCd}/monthly-costs")
    public ResponseEntity<MonthlyCostResponseDto> getDongMonthlyCosts(
            @PathVariable("bjdCd") String bjdCd,
            @RequestParam(value = "rate", required = false) BigDecimal rate,
            @ModelAttribute FilterRequestDto filter) {

        return ResponseEntity.ok(regionService.getDongMonthlyCosts(bjdCd, rate, filter));
    }
}
