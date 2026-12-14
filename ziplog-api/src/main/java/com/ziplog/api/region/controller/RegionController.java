package com.ziplog.api.region.controller;

import com.ziplog.api.region.dto.DongSearchResponseDto;
import com.ziplog.api.region.service.RegionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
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
}
