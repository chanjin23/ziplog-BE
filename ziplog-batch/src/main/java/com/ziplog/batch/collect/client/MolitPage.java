package com.ziplog.batch.collect.client;

import java.util.List;
import java.util.Map;

/**
 * API 응답 한 페이지. items 는 item 마다 "응답 필드 → 원문" (공백 " " 도 그대로)
 */
public record MolitPage(
        String resultCode,                  // resultCode, 게이트웨이 오류면 returnReasonCode
        String resultMsg,                   // resultMsg, 게이트웨이 오류면 returnAuthMsg
        Integer totalCount,                 // 전체 건수 (오류 응답이면 null)
        List<Map<String, String>> items) {

    public boolean isSuccess() {
        return MolitApiConstants.SUCCESS_CODE.equals(resultCode);
    }

    public boolean isQuotaExceeded() {
        return MolitApiConstants.QUOTA_EXCEEDED_CODE.equals(resultCode);
    }
}
