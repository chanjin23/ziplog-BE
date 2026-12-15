package com.ziplog.batch.collect.service;

import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.dto.CollectUnit;
import com.ziplog.batch.collect.dto.CoreLoadTarget;
import com.ziplog.batch.collect.mapper.CoreLoadMapper;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 2단계 정제: 수집 단위 하나를 core 에 반영한다 (SDD-003 §10.3).
 * 단위 하나 = 트랜잭션 하나(REQUIRES_NEW)라 Step 트랜잭션과 따로 바로 커밋되고, 실패하면 그 단위만 롤백된다 (D19·D23)
 */
@Slf4j
@Service
public class CoreLoadService {

    private final CoreLoadMapper coreLoadMapper;
    private final TransactionTemplate newTransaction;

    public CoreLoadService(CoreLoadMapper coreLoadMapper, PlatformTransactionManager transactionManager) {
        this.coreLoadMapper = coreLoadMapper;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * 반영 대기 단위 중 after 다음 하나 (api_type → 구 → 월). after 가 null 이면 처음부터
     */
    @Transactional(readOnly = true)
    public Optional<CollectUnit> findNextPendingUnit(CollectUnit after) {
        return coreLoadMapper.findNextPendingUnit(after);
    }

    /**
     * @return 반영(또는 표시)에 성공하면 true. 실패하면 롤백하고 false — 단위는 대기로 남는다 (D23)
     */
    public boolean load(CollectUnit unit) {
        try {
            newTransaction.executeWithoutResult(status -> loadInTransaction(unit));
            return true;
        } catch (RuntimeException e) {
            log.error("[{}] core 반영 실패", unit, e);
            return false;
        }
    }

    private void loadInTransaction(CollectUnit unit) {
        // 대기 job 이 있는 단위라 SUCCESS job 이 반드시 있다
        CoreLoadTarget target = coreLoadMapper.findLatestSuccessJob(unit).orElseThrow();
        if (!target.applied()) {
            replace(unit, target);
        }
        int superseded = coreLoadMapper.markSuperseded(unit);
        if (superseded > 0) {
            log.info("[{}] 최신이 아닌 수집 job {}건은 반영 표시만 함", unit, superseded);
        }
    }

    // building upsert → apt_seq·road_nm → core DELETE → INSERT … SELECT → 반영 표시 (§10.3)
    private void replace(CollectUnit unit, CoreLoadTarget target) {
        MolitApiType type = unit.apiType();
        long collectJobId = target.collectJobId();

        coreLoadMapper.upsertBuildings(unit, collectJobId);
        if (type == MolitApiType.APT_RENT) {
            coreLoadMapper.fillAptSeqAndRoadNm(unit, collectJobId);
        }
        coreLoadMapper.deleteCore(unit);
        int coreLoaded = type.isTrade()
                ? coreLoadMapper.insertTrades(unit, collectJobId)
                : coreLoadMapper.insertRents(unit, collectJobId);
        coreLoadMapper.markApplied(collectJobId, coreLoaded);

        int skipped = target.loadedCount() - coreLoaded;
        if (skipped > 0) {
            log.warn("[{}] raw {}건 → core {}건 (변환 불가 {}건 제외, collectJobId={})", unit, target.loadedCount(),
                    coreLoaded, skipped, collectJobId);
        } else {
            log.info("[{}] raw {}건 → core {}건", unit, target.loadedCount(), coreLoaded);
        }
    }
}
