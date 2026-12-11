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
 * collectJob: 수집 요청 1건 = JobExecution 1개 (JobParameters requestId). Step 하나, Tasklet 이 단위를 하나씩 처리 (D3)
 */
@Configuration
@RequiredArgsConstructor
public class CollectJobConfig {

    public static final String JOB_NAME = "collectJob";
    public static final String STEP_NAME = "collectStep";
    public static final String PARAM_REQUEST_ID = "requestId";

    private final JobRepository jobRepository;
    private final PlatformTransactionManager transactionManager;

    @Bean
    public Job collectJob(Step collectStep, CollectJobListener collectJobListener) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .listener(collectJobListener)
                .start(collectStep)
                .build();
    }

    @Bean
    public Step collectStep(CollectUnitTasklet collectUnitTasklet) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .tasklet(collectUnitTasklet, transactionManager)
                .build();
    }
}
