package com.ziplog.api.common.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 공통 필터 쿼리 (API.md §2.1). FE URL 쿼리를 그대로 받는다: 값 해석·검증은 FilterResolver 가 한다.
 * 쿼리 바인딩을 생성자로 하므로 생성자는 하나만 둔다
 */
@Getter
@AllArgsConstructor
public class FilterRequestDto {

    private String house;           // apt,villa,officetel (콤마 구분, 없으면 전체)
    private String size;            // all, r1, r15, r2, r3
    private String period;          // 6, 12
    private String renew;           // 1 이면 갱신 계약 포함
    private String deal;            // sale, jeonse, wolse (4.3·4.5)
    private String dep;             // d1, d2, d3 (없으면 서울 최다 구간)
}
