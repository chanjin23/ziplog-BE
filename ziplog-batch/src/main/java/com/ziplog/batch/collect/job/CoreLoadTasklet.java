package com.ziplog.batch.collect.job;

import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.dto.CollectUnit;
import com.ziplog.batch.collect.service.CoreLoadService;
import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

/**
 * coreLoadStep: execute() 한 번에 반영 대기 단위 하나 (SDD-003 D19).
 * 진행 위치는 ExecutionContext 에 마지막 단위 키로 둔다(keyset) — 실패해 대기로 남은 단위를 다시 집지 않는다.
 * 실패 단위가 있으면 마지막에 COLLECT-004 로 Step 을 실패시킨다 (D23)
 */
@Component
@RequiredArgsConstructor
public class CoreLoadTasklet implements Tasklet {

    private static final String CURSOR = "coreLoadCursor";
    private static final String FAILED_COUNT = "coreLoadFailedCount";
    private static final DateTimeFormatter YYYYMM = DateTimeFormatter.ofPattern("yyyyMM");

    private final CoreLoadService coreLoadService;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        ExecutionContext context = contribution.getStepExecution().getExecutionContext();
        Optional<CollectUnit> next = coreLoadService.findNextPendingUnit(fromCursor(context.getString(CURSOR, null)));
        if (next.isEmpty()) {
            int failed = context.getInt(FAILED_COUNT, 0);
            if (failed > 0) {
                throw new GlobalException(ErrorCode.COLLECT_CORE_LOAD_FAILED, "정제 실패 단위 " + failed + "개");
            }
            return RepeatStatus.FINISHED;
        }

        CollectUnit unit = next.get();
        if (!coreLoadService.load(unit)) {
            context.putInt(FAILED_COUNT, context.getInt(FAILED_COUNT, 0) + 1);
        }
        context.putString(CURSOR, toCursor(unit));
        contribution.incrementWriteCount(1);
        return RepeatStatus.CONTINUABLE;
    }

    // "APT_TRADE:11680:202410"
    static String toCursor(CollectUnit unit) {
        return unit.apiType().name() + ":" + unit.lawdCd() + ":" + unit.dealYmd();
    }

    static CollectUnit fromCursor(String cursor) {
        if (cursor == null) {
            return null;
        }
        String[] parts = cursor.split(":");
        return new CollectUnit(MolitApiType.valueOf(parts[0]), parts[1], YearMonth.parse(parts[2], YYYYMM));
    }
}
