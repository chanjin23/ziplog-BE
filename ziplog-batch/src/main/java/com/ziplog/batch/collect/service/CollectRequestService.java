package com.ziplog.batch.collect.service;

import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.dto.CollectAvgPages;
import com.ziplog.batch.collect.dto.CollectJobStatusCount;
import com.ziplog.batch.collect.dto.CollectRequest;
import com.ziplog.batch.collect.dto.CollectRequestCreateRequestDto;
import com.ziplog.batch.collect.mapper.CollectMapper;
import com.ziplog.batch.common.config.CollectProperties;
import com.ziplog.batch.common.exception.ErrorCode;
import com.ziplog.batch.common.exception.GlobalException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 수집 요청 등록·검증·상태 전이 (SDD-003 §5). 상태: PENDING → RUNNING → DONE / FAILED
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CollectRequestService {

    public static final String SOURCE_MANUAL = "MANUAL";
    public static final String SOURCE_SCHEDULED = "SCHEDULED";

    private static final DateTimeFormatter YYYYMM = DateTimeFormatter.ofPattern("yyyyMM");

    private final CollectMapper collectMapper;
    private final CollectProperties properties;

    /**
     * 요청 등록. 수동은 검증 실패·겹침이면 예외, 정기는 겹치면 건너뛰고 빈 값 (D6)
     */
    @Transactional
    public Optional<CollectRequest> register(CollectRequestCreateRequestDto dto) {
        boolean scheduled = SOURCE_SCHEDULED.equals(dto.source());
        List<MolitApiType> types = validateTypes(dto.dataTypes());
        List<String> sggCds = resolveSggCds(dto.sggCds());   // 비어 있으면 수집 대상 구 전체
        validateRange(types, dto.fromYm(), dto.toYm());

        // 단위 수 = 종류 × 구 × 월. 수동 요청만 한도로 막는다 (API 일일 트래픽 보호)
        int months = (int) (dto.fromYm().until(dto.toYm(), ChronoUnit.MONTHS) + 1);
        int unitCount = types.size() * sggCds.size() * months;
        if (!scheduled && unitCount > properties.maxUnitsPerRequest()) {
            throw new GlobalException(ErrorCode.COLLECT_UNIT_LIMIT_EXCEEDED,
                    "단위 " + unitCount + "개 > 한도 " + properties.maxUnitsPerRequest() + "개");
        }

        // advisory lock 으로 등록을 한 줄로 세운다: 겹침 검사와 INSERT 사이에 다른 등록이 끼지 않게
        collectMapper.lockRequestRegister();
        // 진행 중(PENDING·RUNNING) 요청과 종류·구·기간이 하나라도 겹치면 같은 단위를 두 번 받게 된다
        if (collectMapper.countOverlappedRequests(types, sggCds, dto.fromYm(), dto.toYm()) > 0) {
            if (scheduled) {
                log.warn("정기 수집 건너뜀: 진행 중 요청과 범위가 겹침 ({}~{})", dto.fromYm(), dto.toYm());
                return Optional.empty();
            }
            throw new GlobalException(ErrorCode.COLLECT_REQUEST_OVERLAPPED);
        }

        long requestId = collectMapper.insertRequest(dto.source(), types, sggCds, dto.fromYm(), dto.toYm(),
                dto.reason(), unitCount);
        log.info("수집 요청 등록: requestId={}, source={}, 종류={}, 구 {}개, {}~{}, 단위 {}개", requestId, dto.source(),
                types, sggCds.size(), dto.fromYm(), dto.toYm(), unitCount);
        return collectMapper.findRequest(requestId);
    }

    /**
     * 정기 수집 요청 (D5): 매일 최근 dailyMonths 개월, 매월 1일은 최근 monthlyMonths 개월. 6종, 수집 대상 구 전체
     */
    @Transactional
    public Optional<CollectRequest> registerScheduled(LocalDate today) {
        int months = today.getDayOfMonth() == 1 ? properties.monthlyMonths() : properties.dailyMonths();
        YearMonth to = YearMonth.from(today);
        YearMonth from = to.minusMonths(months - 1L);
        List<String> allTypes = Arrays.stream(MolitApiType.values()).map(Enum::name).toList();
        return register(new CollectRequestCreateRequestDto(SOURCE_SCHEDULED, allTypes, List.of(), from, to,
                "정기 수집 (최근 " + months + "개월)"));
    }

    @Transactional
    public Optional<Long> claimNext() {
        return collectMapper.claimNextRequest();
    }

    @Transactional(readOnly = true)
    public CollectRequest getRequest(long requestId) {
        return collectMapper.findRequest(requestId)
                .orElseThrow(() -> new GlobalException(ErrorCode.COLLECT_REQUEST_NOT_FOUND, "requestId=" + requestId));
    }

    @Transactional
    public void markExecution(long requestId, long jobExecutionId) {
        collectMapper.updateRequestExecution(requestId, jobExecutionId);
    }

    /**
     * 요청 마무리 (§5.4). 모든 단위 SUCCESS 면 DONE, 아니면 FAILED
     */
    @Transactional
    public String finish(long requestId, String jobFailureMessage) {
        CollectRequest request = getRequest(requestId);
        Map<String, Long> counts = collectMapper.countJobsByStatus(requestId).stream()
                .collect(Collectors.toMap(CollectJobStatusCount::status, CollectJobStatusCount::count));
        long success = counts.getOrDefault("SUCCESS", 0L);
        long failed = counts.getOrDefault("FAILED", 0L);

        // Job 이 COMPLETED 여도 FAILED 단위가 있으면 요청은 FAILED. 전부 SUCCESS 일 때만 DONE
        String errorMessage = null;
        if (jobFailureMessage != null) {
            errorMessage = jobFailureMessage;   // 한도 초과 등으로 Job 자체가 실패
        } else if (failed > 0 || success != request.unitCount()) {
            errorMessage = "실패 단위 " + failed + "개, 성공 " + success + "/" + request.unitCount();
        }
        String status = errorMessage == null ? "DONE" : "FAILED";
        collectMapper.finishRequest(requestId, status, errorMessage);
        log.info("수집 요청 종료: requestId={}, status={}, 성공 {}/{}, 실패 {}", requestId, status, success,
                request.unitCount(), failed);
        return status;
    }

    @Transactional
    public void fail(long requestId, String errorMessage) {
        collectMapper.finishRequest(requestId, "FAILED", errorMessage);
    }

    /**
     * 기동 시 정리 (D10): RUNNING 으로 남은 요청·job 을 FAILED 로
     */
    @Transactional
    public void failRunning(String errorMessage) {
        int jobs = collectMapper.failRunningJobs(errorMessage);
        int requests = collectMapper.failRunningRequests(errorMessage);
        if (jobs + requests > 0) {
            log.warn("재기동 정리: RUNNING 요청 {}건, 수집 job {}건을 FAILED 로 바꿈", requests, jobs);
        }
    }

    /**
     * 예상 호출 수 = 종류별 단위 수 × 평균 호출 페이지 수 (이력이 없으면 1)
     */
    @Transactional(readOnly = true)
    public long estimateCalls(CollectRequest request) {
        Map<MolitApiType, Double> avgPages = collectMapper.findAvgPagesByType().stream()
                .collect(Collectors.toMap(CollectAvgPages::apiType, CollectAvgPages::avgPages));
        int perType = request.unitCount() / request.dataTypes().size();
        return Math.round(request.dataTypes().stream()
                .mapToDouble(type -> perType * avgPages.getOrDefault(type, 1.0))
                .sum());
    }

    private List<MolitApiType> validateTypes(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER, "dataTypes 가 비어 있음");
        }
        try {
            return codes.stream().map(String::trim).distinct().map(MolitApiType::valueOf).sorted().toList();
        } catch (IllegalArgumentException e) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER, "알 수 없는 dataTypes " + codes, e);
        }
    }

    private List<String> resolveSggCds(List<String> sggCds) {
        if (sggCds == null || sggCds.isEmpty()) {
            return collectMapper.findEnabledSggCds();
        }
        List<String> requested = sggCds.stream().map(String::trim).distinct().sorted().toList();
        if (!new HashSet<>(collectMapper.findAllSggCds()).containsAll(requested)) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER, "core.region 에 없는 구 " + requested);
        }
        return requested;
    }

    private void validateRange(List<MolitApiType> types, YearMonth from, YearMonth to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER, "기간 " + from + "~" + to);
        }
        YearMonth thisMonth = YearMonth.now(properties.zone());
        if (to.isAfter(thisMonth)) {
            throw new GlobalException(ErrorCode.INVALID_PARAMETER, "끝 월 " + to + " 이 이번 달 " + thisMonth + " 이후");
        }
        for (MolitApiType type : types) {
            YearMonth start = YearMonth.parse(type.getStartYm(), YYYYMM);
            if (from.isBefore(start)) {
                throw new GlobalException(ErrorCode.INVALID_PARAMETER, type + " 제공 시작월 " + start + " 이전");
            }
        }
    }
}
