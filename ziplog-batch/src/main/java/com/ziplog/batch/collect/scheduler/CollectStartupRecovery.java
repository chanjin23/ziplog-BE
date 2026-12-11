package com.ziplog.batch.collect.scheduler;

import com.ziplog.batch.collect.job.CollectJobConfig;
import com.ziplog.batch.collect.service.CollectRequestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/**
 * 기동 시 정리 (D10). 스케줄러가 시작되기 전(모든 싱글턴 생성 직후, Flyway 적용 후)에 실행된다.
 * 상주 모드에서만 켠다: 수동 등록 프로세스가 돌고 있는 상주 batch 의 실행을 끊으면 안 된다
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("ziplog.collect.worker-enabled")
public class CollectStartupRecovery implements SmartInitializingSingleton {

    public static final String RESTART_MESSAGE = "batch 재기동으로 중단";

    private final CollectRequestService collectRequestService;
    private final JobRepository jobRepository;
    private final JobOperator jobOperator;

    @Override
    public void afterSingletonsInstantiated() {
        recover();
    }

    public void recover() {
        collectRequestService.failRunning(RESTART_MESSAGE);
        for (JobExecution execution : jobRepository.findRunningJobExecutions(CollectJobConfig.JOB_NAME)) {
            jobOperator.recover(execution);
            log.warn("중단된 Job 실행을 FAILED 로 표시: jobExecutionId={}", execution.getId());
        }
    }
}
