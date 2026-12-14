package com.ziplog.api.region.service;

import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.entity.LegalDong;
import com.ziplog.api.region.entity.Region;
import com.ziplog.api.region.repository.LegalDongRepository;
import com.ziplog.api.region.repository.RegionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 구·동 존재 확인 (API.md §7 REGION-001·002)
 */
@Component
@RequiredArgsConstructor
public class RegionValidate {

    public static final String LEVEL_UMD = "UMD";

    private final RegionRepository regionRepository;
    private final LegalDongRepository legalDongRepository;

    // core.region 에 있는 구
    public Region validateGu(String sggCd) {
        return regionRepository.findById(sggCd)
                .orElseThrow(() -> new GlobalException(ErrorCode.REGION_NOT_FOUND_BY_SGG_CD));
    }

    // 서울(core.region 에 있는 구)의 활성 읍면동
    public LegalDong validateDong(String bjdCd) {
        return legalDongRepository.findById(bjdCd)
                .filter(dong -> LEVEL_UMD.equals(dong.getLevel()) && Boolean.TRUE.equals(dong.getIsActive()))
                .filter(dong -> regionRepository.existsById(dong.getSggCd()))
                .orElseThrow(() -> new GlobalException(ErrorCode.DONG_NOT_FOUND_BY_BJD_CD));
    }
}
