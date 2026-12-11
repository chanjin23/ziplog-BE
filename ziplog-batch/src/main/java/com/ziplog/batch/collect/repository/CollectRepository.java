package com.ziplog.batch.collect.repository;

import com.ziplog.batch.collect.client.MolitApiType;
import com.ziplog.batch.collect.dto.CollectRequest;
import com.ziplog.batch.collect.dto.CollectUnit;
import java.sql.Array;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 수집 요청·수집 job·raw 적재 (JdbcTemplate). 트랜잭션 경계는 서비스가 정한다
 */
@Repository
@RequiredArgsConstructor
public class CollectRepository {

    private static final DateTimeFormatter YYYYMM = DateTimeFormatter.ofPattern("yyyyMM");

    private final JdbcTemplate jdbcTemplate;

    public List<String> findEnabledSggCds() {
        return jdbcTemplate.queryForList(CollectSql.SELECT_ENABLED_SGG_CDS, String.class);
    }

    public List<String> findAllSggCds() {
        return jdbcTemplate.queryForList(CollectSql.SELECT_ALL_SGG_CDS, String.class);
    }

    public void lockRequestRegister() {
        jdbcTemplate.query(CollectSql.LOCK_REQUEST_REGISTER, rs -> {
        });
    }

    public long countOverlappedRequests(List<MolitApiType> types, List<String> sggCds, YearMonth from, YearMonth to) {
        Long count = jdbcTemplate.queryForObject(CollectSql.COUNT_OVERLAPPED_REQUESTS, Long.class,
                toPgArray(types.stream().map(Enum::name).toList()), toPgArray(sggCds),
                to.format(YYYYMM), from.format(YYYYMM));
        return count == null ? 0 : count;
    }

    public long insertRequest(String source, List<MolitApiType> types, List<String> sggCds,
                              YearMonth from, YearMonth to, String reason, int unitCount) {
        return jdbcTemplate.queryForObject(CollectSql.INSERT_REQUEST, Long.class,
                source, toPgArray(types.stream().map(Enum::name).toList()), toPgArray(sggCds),
                from.format(YYYYMM), to.format(YYYYMM), reason, unitCount);
    }

    public Optional<CollectRequest> findRequest(long requestId) {
        return jdbcTemplate.query(CollectSql.SELECT_REQUEST, this::mapRequest, requestId).stream().findFirst();
    }

    public Optional<Long> claimNextRequest() {
        return jdbcTemplate.queryForList(CollectSql.CLAIM_NEXT_REQUEST, Long.class).stream().findFirst();
    }

    public void updateRequestExecution(long requestId, long jobExecutionId) {
        jdbcTemplate.update(CollectSql.UPDATE_REQUEST_EXECUTION, jobExecutionId, requestId);
    }

    public void finishRequest(long requestId, String status, String errorMessage) {
        jdbcTemplate.update(CollectSql.FINISH_REQUEST, status, errorMessage, requestId);
    }

    public Map<String, Long> countJobsByStatus(long requestId) {
        Map<String, Long> counts = new HashMap<>();
        jdbcTemplate.query(CollectSql.COUNT_JOBS_BY_STATUS,
                rs -> {
                    counts.put(rs.getString(1), rs.getLong(2));
                }, requestId);
        return counts;
    }

    public Map<MolitApiType, Double> findAvgPagesByType() {
        Map<MolitApiType, Double> avg = new EnumMap<>(MolitApiType.class);
        jdbcTemplate.query(CollectSql.SELECT_AVG_PAGES,
                rs -> {
                    avg.put(MolitApiType.valueOf(rs.getString(1)), rs.getDouble(2));
                });
        return avg;
    }

    public long insertJob(CollectUnit unit, long requestId, Long jobExecutionId) {
        return jdbcTemplate.queryForObject(CollectSql.INSERT_JOB, Long.class,
                unit.apiType().name(), unit.lawdCd(), unit.dealYmd(), requestId, jobExecutionId);
    }

    public void finishJob(long collectJobId, String status, Integer totalCount, int pageCount, int loadedCount,
                          String resultCode, String resultMsg, String errorMessage) {
        jdbcTemplate.update(CollectSql.FINISH_JOB, status, totalCount, pageCount, loadedCount,
                resultCode, truncate(resultMsg, 200), errorMessage, collectJobId);
    }

    /**
     * 한 페이지 raw 적재. item_no = startItemNo + 페이지 내 순번(0부터). 응답에 없는 필드는 NULL
     */
    public int insertRawItems(MolitApiType type, long collectJobId, int startItemNo, List<Map<String, String>> items) {
        if (items.isEmpty()) {
            return 0;
        }
        List<String> fields = type.getFields();
        String sql = CollectSql.INSERT_RAW_TEMPLATE.formatted(type.getRawTable(),
                String.join(", ", type.getColumns()), String.join(", ", Collections.nCopies(fields.size(), "?")));
        int[] result = jdbcTemplate.batchUpdate(sql, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int row) throws SQLException {
                Map<String, String> item = items.get(row);
                ps.setLong(1, collectJobId);
                ps.setInt(2, startItemNo + row);
                for (int i = 0; i < fields.size(); i++) {
                    ps.setString(i + 3, item.get(fields.get(i)));
                }
            }

            @Override
            public int getBatchSize() {
                return items.size();
            }
        });
        return result.length;
    }

    public int failRunningJobs(String errorMessage) {
        return jdbcTemplate.update(CollectSql.FAIL_RUNNING_JOBS, errorMessage);
    }

    public int failRunningRequests(String errorMessage) {
        return jdbcTemplate.update(CollectSql.FAIL_RUNNING_REQUESTS, errorMessage);
    }

    private CollectRequest mapRequest(ResultSet rs, int rowNum) throws SQLException {
        return new CollectRequest(
                rs.getLong("collect_request_id"),
                rs.getString("source"),
                rs.getString("status"),
                Arrays.stream(toStrings(rs.getArray("data_types"))).map(MolitApiType::valueOf).toList(),
                List.of(toStrings(rs.getArray("sgg_cds"))),
                YearMonth.parse(rs.getString("from_ym"), YYYYMM),
                YearMonth.parse(rs.getString("to_ym"), YYYYMM),
                rs.getInt("unit_count"));
    }

    private String[] toStrings(Array array) throws SQLException {
        return (String[]) array.getArray();
    }

    // 값은 검증된 코드(영문·숫자)뿐이라 따옴표 처리가 필요 없다
    private String toPgArray(List<String> values) {
        return "{" + String.join(",", values) + "}";
    }

    private String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
