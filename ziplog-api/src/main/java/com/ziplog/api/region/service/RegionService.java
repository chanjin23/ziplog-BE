package com.ziplog.api.region.service;

import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import com.ziplog.api.region.dto.DongSearchResponseDto;
import com.ziplog.api.region.repository.LegalDongRepository;
import com.ziplog.api.stat.dto.Period;
import com.ziplog.api.stat.service.PeriodService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 구·동 화면 조회 (API.md 4.1~4.7)
 */
@Service
@RequiredArgsConstructor
public class RegionService {

    public static final int SEARCH_LIMIT_MAX = 20;

    private final LegalDongRepository legalDongRepository;
    private final PeriodService periodService;

    // 동 이름 검색 (4.1). 필터와 무관하고, 거래 수는 추이와 같은 24개월
    @Transactional(readOnly = true)
    public List<DongSearchResponseDto> searchDongs(String q, int limit) {
        if (limit < 1 || limit > SEARCH_LIMIT_MAX) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER);
        }
        String keyword = q == null ? "" : q.trim();
        if (keyword.isEmpty()) {
            return List.of();
        }
        Period period = periodService.getTrendPeriod(periodService.getBaseline());
        return legalDongRepository.searchDongs(keyword, period.fromDate(), period.toDateExclusive(), limit).stream()
                .map(row -> new DongSearchResponseDto(
                        row.getSggCd(), row.getGuName(), row.getBjdCd(), row.getDongName(), row.getTradeCount()))
                .toList();
    }
}
