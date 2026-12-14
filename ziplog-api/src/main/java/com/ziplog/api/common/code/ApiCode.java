package com.ziplog.api.common.code;

/**
 * 화면·설정 API 코드값 enum 공통. code 는 URL 쿼리·응답 값(소문자), label 은 /api/meta 로만 내보낸다 (SDD-004 D6)
 */
public interface ApiCode {

    String getCode();

    String getLabel();
}
