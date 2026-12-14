package com.ziplog.api.meta.controller;

import com.ziplog.api.meta.dto.MetaResponseDto;
import com.ziplog.api.meta.service.MetaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/meta")
public class MetaController {

    private final MetaService metaService;

    // 설정값·코드 라벨·데이터 기준일 조회 (5.1)
    @GetMapping
    public ResponseEntity<MetaResponseDto> getMeta() {
        return ResponseEntity.ok(metaService.getMeta());
    }
}
