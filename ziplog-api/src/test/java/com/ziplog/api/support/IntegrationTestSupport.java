package com.ziplog.api.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 실제 PostgreSQL(테스트 DB ziplog_api_test) 통합 테스트 기반. 컨텍스트 기동 전에 DB 를 만들고 Flyway 가 V1~ 을 적용한다.
 * 데이터는 테스트마다 @Sql 픽스처로 넣고 지운다 (SDD-004 §8)
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    static {
        TestDatabase.createIfMissing();
    }
}
