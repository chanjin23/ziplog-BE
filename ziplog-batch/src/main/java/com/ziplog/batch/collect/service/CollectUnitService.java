package com.ziplog.batch.collect.service;

import com.ziplog.batch.collect.client.MolitApiClient;
import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.client.MolitPage;
import com.ziplog.batch.collect.dto.CollectUnit;
import com.ziplog.batch.collect.mapper.CollectMapper;
import com.ziplog.batch.common.config.CollectProperties;
import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 수집 단위 하나: 모든 페이지를 받아 raw 에 적재한다 (SDD-003 §5.3).
 * collect_job 상태 변경과 페이지 적재는 Step 트랜잭션과 따로 바로 커밋한다 (D4)
 */
@Slf4j
@Service
public class CollectUnitService {

    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";

    private final MolitApiClient molitApiClient;
    private final CollectMapper collectMapper;
    private final CollectProperties properties;
    private final TransactionTemplate newTransaction;
    private final Set<String> warnedFields = ConcurrentHashMap.newKeySet();

    public CollectUnitService(MolitApiClient molitApiClient, CollectMapper collectMapper,
                              CollectProperties properties, PlatformTransactionManager transactionManager) {
        this.molitApiClient = molitApiClient;
        this.collectMapper = collectMapper;
        this.properties = properties;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * @return SUCCESS / FAILED. 일일 한도 초과면 단위를 FAILED 로 기록한 뒤 MOLIT-003 예외를 다시 던진다 (D9)
     */
    public String collect(CollectUnit unit, long requestId, Long jobExecutionId) {
        // 단위 기록(collect_job)을 RUNNING 으로 먼저 커밋한다. 이 단위의 raw 행은 모두 이 id 를 가진다
        long collectJobId = newTransaction.execute(status -> collectMapper.insertJob(unit, requestId, jobExecutionId));
        Progress progress = new Progress();
        try {
            // 1페이지의 totalCount 로 전체 페이지 수를 정한다
            MolitPage first = fetch(unit, 1, progress);
            if (first.totalCount() == null) {
                throw new GlobalException(ErrorCode.MOLIT_API_PARSE_FAILED, "totalCount 없음");
            }
            progress.totalCount = first.totalCount();
            int numOfRows = properties.numOfRows();
            int pages = (progress.totalCount + numOfRows - 1) / numOfRows;   // 올림 나눗셈

            // 페이지마다 받자마자 raw 에 넣고 커밋한다 (1페이지는 이미 받았다)
            load(unit, collectJobId, 1, first, progress);
            for (int pageNo = 2; pageNo <= pages; pageNo++) {
                load(unit, collectJobId, pageNo, fetch(unit, pageNo, progress), progress);
            }

            // 건수 검증: 하나라도 빠지면 불완전한 스냅샷이라 FAILED (core 반영 대상이 아니다)
            String status = progress.loaded == progress.totalCount ? STATUS_SUCCESS : STATUS_FAILED;
            String error = STATUS_SUCCESS.equals(status) ? null
                    : "적재 " + progress.loaded + "건 ≠ totalCount " + progress.totalCount;
            finish(collectJobId, status, progress, error);
            log.info("[{}] 총 {}건 중 {}건 적재 ({}페이지)", unit, progress.totalCount, progress.loaded, progress.pages);
            return status;
        } catch (GlobalException e) {
            // 실패해도 FAILED 기록은 따로 커밋돼 남는다. 한도 초과만 다시 던져 요청 전체를 멈춘다
            finish(collectJobId, STATUS_FAILED, progress, e.getMessage());
            if (e.getErrorCode() == ErrorCode.MOLIT_API_QUOTA_EXCEEDED) {
                log.error("[{}] 일일 호출 한도 초과로 요청 중단", unit);
                throw e;
            }
            log.error("[{}] 수집 실패: {}", unit, e.getMessage());
            return STATUS_FAILED;
        } catch (RuntimeException e) {
            finish(collectJobId, STATUS_FAILED, progress, e.toString());
            log.error("[{}] 수집 실패", unit, e);
            return STATUS_FAILED;
        }
    }

    private MolitPage fetch(CollectUnit unit, int pageNo, Progress progress) {
        progress.pages++;
        MolitPage page = molitApiClient.fetchPage(unit.apiType(), unit.lawdCd(), unit.dealYmd(), pageNo);
        progress.resultCode = page.resultCode();
        progress.resultMsg = page.resultMsg();
        // 오류도 HTTP 200 + XML 본문으로 온다. 헤더 resultCode 를 봐야 "거래 0건"과 실패를 구분한다
        if (!page.isSuccess()) {
            throw new GlobalException(ErrorCode.MOLIT_API_RESULT_ERROR,
                    pageNo + "페이지 resultCode=" + page.resultCode() + " " + page.resultMsg());
        }
        return page;
    }

    private void load(CollectUnit unit, long collectJobId, int pageNo, MolitPage page, Progress progress) {
        warnUnknownFields(unit.apiType(), page.items());
        if (page.items().isEmpty()) {
            return;
        }
        // item(Map) → raw 컬럼 순서의 값 목록. 응답에 없는 필드는 NULL
        List<String> fields = unit.apiType().getFields();
        List<List<String>> rows = page.items().stream()
                .map(item -> fields.stream().map(item::get).toList())
                .toList();
        // item_no = (pageNo-1) × numOfRows + 페이지 안 순번(1부터)
        int startItemNo = (pageNo - 1) * properties.numOfRows() + 1;
        // 페이지 하나 = 다중 VALUES INSERT 한 문장, 새 트랜잭션으로 바로 커밋
        Integer inserted = newTransaction.execute(status ->
                collectMapper.insertRawItems(unit.apiType(), collectJobId, startItemNo, rows));
        progress.loaded += inserted == null ? 0 : inserted;
    }

    private void finish(long collectJobId, String status, Progress progress, String errorMessage) {
        newTransaction.executeWithoutResult(tx -> collectMapper.finishJob(collectJobId, status,
                progress.totalCount, progress.pages, progress.loaded, progress.resultCode, progress.resultMsg,
                errorMessage));
    }

    // raw 에 컬럼이 없는 새 필드는 종류별로 한 번만 warn (D11). 컬럼 추가는 새 마이그레이션으로
    private void warnUnknownFields(MolitApiType type, List<Map<String, String>> items) {
        Set<String> unknown = new HashSet<>();
        items.forEach(item -> unknown.addAll(item.keySet()));
        type.getFields().forEach(unknown::remove);
        unknown.removeIf(field -> !warnedFields.add(type + "." + field));
        if (!unknown.isEmpty()) {
            log.warn("{} 응답에 raw 컬럼이 없는 필드 (적재 안 함): {}", type, unknown);
        }
    }

    private static class Progress {
        private Integer totalCount;
        private int pages;
        private int loaded;
        private String resultCode;
        private String resultMsg;
    }
}
