package com.ziplog.batch.collect.job;

import com.ziplog.batch.collect.service.CollectRequestService;
import com.ziplog.batch.common.exception.GlobalException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.stereotype.Component;

/**
 * 요청 상태와 Job 실행을 잇는다: 시작 시 batch_job_execution_id 기록, 종료 시 DONE / FAILED (§5.4)
 */
@Component
@RequiredArgsConstructor
public class CollectJobListener implements JobExecutionListener {

    private final CollectRequestService collectRequestService;

    @Override
    public void beforeJob(JobExecution jobExecution) {
        collectRequestService.markExecution(requestId(jobExecution), jobExecution.getId());
    }

    @Override
    public void afterJob(JobExecution jobExecution) {
        String failure = null;
        if (jobExecution.getStatus() != BatchStatus.COMPLETED) {
            failure = failureMessage(jobExecution.getAllFailureExceptions(), jobExecution.getStatus());
        }
        collectRequestService.finish(requestId(jobExecution), failure);
    }

    private long requestId(JobExecution jobExecution) {
        return jobExecution.getJobParameters().getLong(CollectJobConfig.PARAM_REQUEST_ID);
    }

    // 한도 초과 등 원인 예외의 메시지를 요청 error_message 로 남긴다
    private String failureMessage(List<Throwable> failures, BatchStatus status) {
        for (Throwable failure : failures) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof GlobalException globalException) {
                    return "요청 중단: " + globalException.getMessage();
                }
            }
        }
        return failures.isEmpty() ? "Job " + status : "요청 중단: " + failures.getFirst();
    }
}
