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
        // core 는 가장 최근 SUCCESS 스냅샷 하나로만 만든다. 이미 반영된 스냅샷이면 다시 넣지 않는다
        if (!target.applied()) {
            replace(unit, target);
        }
        // 그보다 오래된 SUCCESS 스냅샷은 넣지 않고 반영 표시만 해서 대기 목록에서 뺀다
        int superseded = coreLoadMapper.markSuperseded(unit);
        if (superseded > 0) {
            log.info("[{}] 최신이 아닌 수집 job {}건은 반영 표시만 함", unit, superseded);
        }
    }

    // building upsert → apt_seq·road_nm → core DELETE → INSERT … SELECT → 반영 표시 (§10.3)
    private void replace(CollectUnit unit, CoreLoadTarget target) {
        MolitApiType type = unit.apiType();
        long collectJobId = target.collectJobId();

        // 1. 거래가 참조할 건물을 먼저 만든다 (자연키로 upsert)
        coreLoadMapper.upsertBuildings(unit, collectJobId);
        // 2. 건물 일련번호(aptSeq)·도로명은 아파트 전월세 응답에만 있다
        if (type == MolitApiType.APT_RENT) {
            coreLoadMapper.fillAptSeqAndRoadNm(unit, collectJobId);
        }
        // 3. (유형, 구, 월) 거래를 통째로 지우고 4. raw 를 변환해 다시 넣는다 (delete → insert 교체)
        coreLoadMapper.deleteCore(unit);
        int coreLoaded = type.isTrade()
                ? coreLoadMapper.insertTrades(unit, collectJobId)
                : coreLoadMapper.insertRents(unit, collectJobId);
        // 5. 반영 표시 (core_applied_at). 여기까지 한 트랜잭션이라 반쯤 지워진 달이 보이지 않는다
        coreLoadMapper.markApplied(collectJobId, coreLoaded);

        // 필수값이 비었거나 변환할 수 없는 행, 다른 달 거래는 INSERT … SELECT 에서 빠진다 (§10.4). 그 차이를 로그로
        int skipped = target.loadedCount() - coreLoaded;
        if (skipped > 0) {
            log.warn("[{}] raw {}건 → core {}건 (변환 불가 {}건 제외, collectJobId={})", unit, target.loadedCount(),
                    coreLoaded, skipped, collectJobId);
        } else {
            log.info("[{}] raw {}건 → core {}건", unit, target.loadedCount(), coreLoaded);
        }
    }
}
