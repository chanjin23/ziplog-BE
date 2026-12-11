-- SDD-003 D2·§4: 수집 요청 테이블. 수동(실행 인자)·정기 수집이 모두 이 테이블을 거쳐 실행된다
CREATE TABLE raw.collect_request (
    collect_request_id     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    source                 VARCHAR(20)   NOT NULL CHECK (source IN ('MANUAL', 'SCHEDULED')),
    status                 VARCHAR(20)   NOT NULL DEFAULT 'PENDING'
                               CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'FAILED')),
    data_types             VARCHAR(20)[] NOT NULL
                               CHECK (cardinality(data_types) > 0
                                      AND data_types <@ ARRAY['APT_TRADE', 'APT_RENT', 'RH_TRADE', 'RH_RENT',
                                                              'OFFI_TRADE', 'OFFI_RENT']::VARCHAR(20)[]),
    sgg_cds                VARCHAR(5)[]  NOT NULL CHECK (cardinality(sgg_cds) > 0),
    from_ym                VARCHAR(6)    NOT NULL CHECK (from_ym ~ '^[0-9]{6}$'),
    to_ym                  VARCHAR(6)    NOT NULL CHECK (to_ym ~ '^[0-9]{6}$'),
    reason                 VARCHAR(200),
    unit_count             INTEGER       NOT NULL,
    batch_job_execution_id BIGINT,
    error_message          TEXT,
    requested_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    started_at             TIMESTAMPTZ,
    finished_at            TIMESTAMPTZ,
    CONSTRAINT ck_collect_request_ym CHECK (from_ym <= to_ym)
);

-- 폴링: 가장 오래된 PENDING 1건
CREATE INDEX ix_collect_request_pending ON raw.collect_request (requested_at) WHERE status = 'PENDING';
-- 겹침 검사: 진행 중 요청만
CREATE INDEX ix_collect_request_active  ON raw.collect_request (status) WHERE status IN ('PENDING', 'RUNNING');

-- 수집 단위 → 요청 연결 (기존 행은 NULL)
ALTER TABLE raw.collect_job
    ADD COLUMN collect_request_id BIGINT REFERENCES raw.collect_request (collect_request_id);

CREATE INDEX ix_collect_job_request ON raw.collect_job (collect_request_id);

-- ===== 한글 주석 =====
COMMENT ON TABLE raw.collect_request                                    IS '수집 요청. 수동·정기 수집 모두 이 테이블에 등록되고 batch 폴링이 1건씩 실행한다. 단위 = 종류 × 구 × 월';
COMMENT ON COLUMN raw.collect_request.collect_request_id                IS '수집 요청 ID (API requestId)';
COMMENT ON COLUMN raw.collect_request.source                            IS '요청 출처 (MANUAL: 실행 인자·관리자 API, SCHEDULED: 정기 수집)';
COMMENT ON COLUMN raw.collect_request.status                            IS '요청 상태 (PENDING/RUNNING/DONE/FAILED). 단위가 하나라도 FAILED 면 FAILED';
COMMENT ON COLUMN raw.collect_request.data_types                        IS '수집 API 종류 목록 (collect_job.api_type 코드)';
COMMENT ON COLUMN raw.collect_request.sgg_cds                           IS '수집 시군구코드 목록 (등록 시 펼친 실제 구 목록)';
COMMENT ON COLUMN raw.collect_request.from_ym                           IS '수집 시작 계약년월 YYYYMM';
COMMENT ON COLUMN raw.collect_request.to_ym                             IS '수집 끝 계약년월 YYYYMM (포함)';
COMMENT ON COLUMN raw.collect_request.reason                            IS '요청 사유';
COMMENT ON COLUMN raw.collect_request.unit_count                        IS '수집 단위 수 = 종류 수 × 구 수 × 개월 수';
COMMENT ON COLUMN raw.collect_request.batch_job_execution_id            IS 'Spring Batch Job 실행 ID (느슨한 참조)';
COMMENT ON COLUMN raw.collect_request.error_message                     IS '요청 단위 실패 사유 (한도 초과, 재기동 중단, 실패 단위 수 등)';
COMMENT ON COLUMN raw.collect_request.requested_at                      IS '등록 시각';
COMMENT ON COLUMN raw.collect_request.started_at                        IS '실행 시작 시각';
COMMENT ON COLUMN raw.collect_request.finished_at                       IS '실행 종료 시각';
COMMENT ON COLUMN raw.collect_job.collect_request_id                    IS '이 단위를 실행한 수집 요청 ID (V21 이전 행은 NULL)';
