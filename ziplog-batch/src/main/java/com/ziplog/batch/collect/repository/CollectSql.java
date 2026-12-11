package com.ziplog.batch.collect.repository;

/**
 * 수집 SQL (SDD-003 §4·§5)
 */
public final class CollectSql {

    private CollectSql() {
    }

    public static final String SELECT_ENABLED_SGG_CDS = """
            SELECT sgg_cd FROM core.region WHERE collect_enabled ORDER BY sgg_cd
            """;

    public static final String SELECT_ALL_SGG_CDS = """
            SELECT sgg_cd FROM core.region ORDER BY sgg_cd
            """;

    // 등록 직렬화: 겹침 검사와 INSERT 사이에 다른 등록이 끼지 않게 한다 (상주 프로세스·수동 등록 프로세스)
    public static final String LOCK_REQUEST_REGISTER = """
            SELECT pg_advisory_xact_lock(hashtext('raw.collect_request'))
            """;

    public static final String COUNT_OVERLAPPED_REQUESTS = """
            SELECT count(*)
            FROM raw.collect_request
            WHERE status IN ('PENDING', 'RUNNING')
              AND data_types && ?::VARCHAR(20)[]
              AND sgg_cds && ?::VARCHAR(5)[]
              AND from_ym <= ?
              AND to_ym >= ?
            """;

    public static final String INSERT_REQUEST = """
            INSERT INTO raw.collect_request (source, data_types, sgg_cds, from_ym, to_ym, reason, unit_count)
            VALUES (?, ?::VARCHAR(20)[], ?::VARCHAR(5)[], ?, ?, ?, ?)
            RETURNING collect_request_id
            """;

    public static final String SELECT_REQUEST = """
            SELECT collect_request_id, source, status, data_types, sgg_cds, from_ym, to_ym, unit_count
            FROM raw.collect_request
            WHERE collect_request_id = ?
            """;

    // 폴링: 가장 오래된 PENDING 1건을 RUNNING 으로 가져온다
    public static final String CLAIM_NEXT_REQUEST = """
            UPDATE raw.collect_request
            SET status = 'RUNNING', started_at = now()
            WHERE collect_request_id = (
                SELECT collect_request_id
                FROM raw.collect_request
                WHERE status = 'PENDING'
                ORDER BY requested_at, collect_request_id
                LIMIT 1
                FOR UPDATE SKIP LOCKED)
            RETURNING collect_request_id
            """;

    public static final String UPDATE_REQUEST_EXECUTION = """
            UPDATE raw.collect_request SET batch_job_execution_id = ? WHERE collect_request_id = ?
            """;

    public static final String FINISH_REQUEST = """
            UPDATE raw.collect_request
            SET status = ?, error_message = ?, finished_at = now()
            WHERE collect_request_id = ?
            """;

    public static final String COUNT_JOBS_BY_STATUS = """
            SELECT status, count(*) FROM raw.collect_job WHERE collect_request_id = ? GROUP BY status
            """;

    // 예상 호출 수: 종류별 평균 호출 페이지 수 (적재 이력이 없으면 1)
    public static final String SELECT_AVG_PAGES = """
            SELECT api_type, avg(GREATEST(page_count, 1))
            FROM raw.collect_job
            WHERE status = 'SUCCESS'
            GROUP BY api_type
            """;

    public static final String INSERT_JOB = """
            INSERT INTO raw.collect_job (api_type, lawd_cd, deal_ymd, status, collect_request_id, batch_job_execution_id)
            VALUES (?, ?, ?, 'RUNNING', ?, ?)
            RETURNING collect_job_id
            """;

    public static final String FINISH_JOB = """
            UPDATE raw.collect_job
            SET status = ?, total_count = ?, page_count = ?, loaded_count = ?,
                result_code = ?, result_msg = ?, error_message = ?, finished_at = now()
            WHERE collect_job_id = ?
            """;

    // raw 적재: %s = 테이블, 컬럼 목록, 자리표시자 (MolitApiType 에서 만든다)
    public static final String INSERT_RAW_TEMPLATE = """
            INSERT INTO %s (collect_job_id, item_no, %s)
            VALUES (?, ?, %s)
            """;

    // 기동 시 정리 (SDD-003 D10)
    public static final String FAIL_RUNNING_JOBS = """
            UPDATE raw.collect_job
            SET status = 'FAILED', error_message = ?, finished_at = now()
            WHERE status = 'RUNNING'
            """;

    public static final String FAIL_RUNNING_REQUESTS = """
            UPDATE raw.collect_request
            SET status = 'FAILED', error_message = ?, finished_at = now()
            WHERE status = 'RUNNING'
            """;
}
