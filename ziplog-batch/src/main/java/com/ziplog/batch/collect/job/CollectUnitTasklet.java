package com.ziplog.batch.collect.job;

import com.ziplog.batch.collect.dto.CollectUnit;
import com.ziplog.batch.collect.service.CollectRequestService;
import com.ziplog.batch.collect.service.CollectUnitService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

/**
 * execute() 한 번에 수집 단위 하나 (D4). 진행 위치는 StepExecution 의 ExecutionContext(unitIndex)에 둔다
 */
@Component
@RequiredArgsConstructor
public class CollectUnitTasklet implements Tasklet {

    private static final String UNIT_INDEX = "unitIndex";

    private final CollectRequestService collectRequestService;
    private final CollectUnitService collectUnitService;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        StepExecution stepExecution = contribution.getStepExecution();
        long requestId = stepExecution.getJobExecution().getJobParameters()
                .getLong(CollectJobConfig.PARAM_REQUEST_ID);
        ExecutionContext context = stepExecution.getExecutionContext();
        int index = context.getInt(UNIT_INDEX, 0);

        List<CollectUnit> units = collectRequestService.getRequest(requestId).toUnits();
        if (index >= units.size()) {
            return RepeatStatus.FINISHED;
        }

        // 한도 초과(MOLIT-003)는 예외로 올라가 Step·Job 이 FAILED 가 되고 남은 단위는 실행하지 않는다 (D9)
        collectUnitService.collect(units.get(index), requestId, stepExecution.getJobExecution().getId());
        context.putInt(UNIT_INDEX, index + 1);
        contribution.incrementWriteCount(1);
        return index + 1 < units.size() ? RepeatStatus.CONTINUABLE : RepeatStatus.FINISHED;
    }
}
