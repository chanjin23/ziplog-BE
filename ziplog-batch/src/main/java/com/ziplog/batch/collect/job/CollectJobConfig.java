package com.ziplog.batch.collect.job;

import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * collectJob: 수집 요청 1건 = JobExecution 1개 (JobParameters requestId) (D3).
 * collectStep(API → raw, 단위를 하나씩) → coreLoadStep(raw → core, 반영 대기 단위 전부) (D17)
 */
@Configuration
@RequiredArgsConstructor
public class CollectJobConfig {

    public static final String JOB_NAME = "collectJob";
    public static final String STEP_NAME = "collectStep";
    public static final String CORE_LOAD_STEP_NAME = "coreLoadStep";
    public static final String PARAM_REQUEST_ID = "requestId";

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;

    // Step 빈이 두 개라 파라미터 이름(collectStep·coreLoadStep)으로 골라 주입된다 (-parameters 컴파일 옵션 필요)
    @Bean
    public Job collectJob(Step collectStep, Step coreLoadStep, CollectJobListener collectJobListener) {
        // collectStep 이 FAILED(한도 초과 등)면 coreLoadStep 은 돌지 않는다. 받은 단위는 다음 요청이 반영한다
        return new JobBuilder(JOB_NAME, jobRepository)
                .listener(collectJobListener)   // Job 앞뒤: 요청에 실행 id 기록 / DONE·FAILED 마감
                .start(collectStep)             // 1단계 API → raw
                .next(coreLoadStep)             // 2단계 raw → core (앞 Step 이 COMPLETED 일 때만)
                .build();
    }

    // Tasklet Step: execute() 가 CONTINUABLE 을 돌려주면 Step 트랜잭션을 커밋하고 다시 부른다
    @Bean
    public Step collectStep(CollectUnitTasklet collectUnitTasklet) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .tasklet(collectUnitTasklet, transactionManager)
                .build();
    }

    @Bean
    public Step coreLoadStep(CoreLoadTasklet coreLoadTasklet) {
        return new StepBuilder(CORE_LOAD_STEP_NAME, jobRepository)
                .tasklet(coreLoadTasklet, transactionManager)
                .build();
    }
}
