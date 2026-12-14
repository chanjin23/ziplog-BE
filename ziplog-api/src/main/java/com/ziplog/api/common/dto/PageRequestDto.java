package com.ziplog.api.common.dto;

import com.ziplog.api.common.exception.ErrorCode;
import com.ziplog.api.common.exception.GlobalException;
import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 페이징 쿼리 (API.md §2.2). size 가 크기 필터 이름이라 Spring Pageable 을 쓰지 않는다 (API3). 생성자 바인딩
 */
@Getter
@AllArgsConstructor
public class PageRequestDto {

    public static final int DEFAULT_PAGE_SIZE = 30;
    public static final int MAX_PAGE_SIZE = 100;

    private Integer page;           // 0부터, 기본 0
    private Integer pageSize;       // 기본 30, 최대 100

    // 기본값을 채우고 범위를 확인한다. 범위 밖은 400 COMMON-001
    public PageRequestDto normalize() {
        int resolvedPage = page == null ? 0 : page;
        int resolvedPageSize = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
        if (resolvedPage < 0 || resolvedPageSize < 1 || resolvedPageSize > MAX_PAGE_SIZE) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER);
        }
        return new PageRequestDto(resolvedPage, resolvedPageSize);
    }

    public long offset() {
        return (long) page * pageSize;
    }
}
