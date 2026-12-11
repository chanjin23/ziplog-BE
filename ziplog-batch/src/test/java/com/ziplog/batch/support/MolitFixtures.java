package com.ziplog.batch.support;

import java.io.IOException;
import java.io.InputStream;

/**
 * 실거래가 API 응답 픽스처 (src/test/resources/molit). 신규 4종은 강남 2024-10 실제 응답에서 2건만 남겼다
 */
public final class MolitFixtures {

    private MolitFixtures() {
    }

    public static byte[] load(String name) {
        try (InputStream in = MolitFixtures.class.getResourceAsStream("/molit/" + name + ".xml")) {
            if (in == null) {
                throw new IllegalStateException("픽스처 없음: " + name);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("픽스처 읽기 실패: " + name, e);
        }
    }
}
