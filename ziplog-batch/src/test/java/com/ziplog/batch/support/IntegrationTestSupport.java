package com.ziplog.batch.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 실제 PostgreSQL(테스트 DB) 통합 테스트 기반. 컨텍스트 기동 전에 DB 를 만들고 Flyway 가 V1~ 을 적용한다
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    static {
        TestDatabase.createIfMissing();
    }
}
