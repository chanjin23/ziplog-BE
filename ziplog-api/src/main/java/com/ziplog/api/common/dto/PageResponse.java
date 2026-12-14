package com.ziplog.api.common.dto;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 페이징 응답 (API.md §3.6). Spring Page 를 그대로 내보내지 않는다
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageResponse<T> {

    private List<T> content;        // 목록
    private int page;               // 현재 페이지 (0부터)
    private int pageSize;           // 페이지 크기
    private long totalElements;     // 전체 건수
    private boolean hasNext;        // 다음 페이지 여부

    public static <T> PageResponse<T> of(List<T> content, int page, int pageSize, long totalElements) {
        return new PageResponse<>(content, page, pageSize, totalElements, (long) (page + 1) * pageSize < totalElements);
    }
}
