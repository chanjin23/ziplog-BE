package com.ziplog.batch.collect.scheduler;

import com.ziplog.batch.collect.job.CollectJobConfig;
import com.ziplog.batch.collect.service.CollectRequestService;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 폴링 (TRD A10): PENDING 요청을 오래된 순으로 1건씩 RUNNING 으로 가져와 collectJob 을 실행한다.
 * Job 은 이 스레드에서 끝까지 돈다. 대기 요청이 남아 있으면 이어서 처리한다
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("ziplog.collect.worker-enabled")
public class CollectRequestPoller {

    private final CollectRequestService collectRequestService;
    private final JobOperator jobOperator;
    private final Job collectJob;

    @Scheduled(fixedDelayString = "${ziplog.collect.poll-delay}",
            initialDelayString = "${ziplog.collect.poll-initial-delay}")
    public void poll() {
        Optional<Long> next;
        while ((next = collectRequestService.claimNext()).isPresent()) {
            run(next.get());
        }
    }

    private void run(long requestId) {
        log.info("수집 요청 실행 시작: requestId={}", requestId);
        try {
            jobOperator.start(collectJob, new JobParametersBuilder()
                    .addLong(CollectJobConfig.PARAM_REQUEST_ID, requestId)
                    .toJobParameters());
        } catch (Exception e) {
            log.error("수집 요청 실행 실패: requestId={}", requestId, e);
            collectRequestService.fail(requestId, "Job 실행 실패: " + e.getMessage());
        }
    }
}
