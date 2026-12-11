package com.ziplog.batch.collect.client;

/**
 * 국토교통부 실거래가 API 상수
 */
public final class MolitApiConstants {

    private MolitApiConstants() {
    }

    public static final String SUCCESS_CODE = "000";            // 정상 resultCode
    public static final String QUOTA_EXCEEDED_CODE = "22";      // 게이트웨이 returnReasonCode: 일일 호출 한도 초과
}
