-- SDD-002 D3·D4·D7·D8·D12: 주거 유형 통합 전월세 정제 (core.apt_rent 대체)
CREATE TABLE core.rent (
    rent_id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    building_id       BIGINT        NOT NULL REFERENCES core.building (building_id),
    house_type        VARCHAR(10)   NOT NULL CHECK (house_type IN ('APT', 'VILLA', 'OFFICETEL')),
    sgg_cd            VARCHAR(5)    NOT NULL,
    umd_nm            VARCHAR(50)   NOT NULL,
    bjd_cd            VARCHAR(10)   REFERENCES core.legal_dong (bjd_cd),
    deal_ym           VARCHAR(6)    NOT NULL,
    deal_date         DATE          NOT NULL,
    rent_type         VARCHAR(10)   NOT NULL CHECK (rent_type IN ('JEONSE', 'WOLSE')),
    deposit           BIGINT        NOT NULL,
    monthly_rent      BIGINT        NOT NULL,
    exclu_use_ar      NUMERIC(8, 2) NOT NULL,
    floor             SMALLINT,
    build_year        SMALLINT,
    contract_type     VARCHAR(10)   CHECK (contract_type IN ('NEW', 'RENEWAL')),
    contract_start_ym VARCHAR(6),
    contract_end_ym   VARCHAR(6),
    is_rr_right_used  BOOLEAN,
    pre_deposit       BIGINT,
    pre_monthly_rent  BIGINT,
    collect_job_id    BIGINT        NOT NULL,
    raw_id            BIGINT        NOT NULL,
    loaded_at         TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- 구 단위 조회 + 단위 (house_type, 구, 월) 교체 시 deal_date 범위 조건
CREATE INDEX ix_rent_sgg_date      ON core.rent (sgg_cd, deal_date);
-- 동 단위 조회 (API 4.5~4.8, 4.12)
CREATE INDEX ix_rent_bjd_date      ON core.rent (bjd_cd, deal_date);
-- 건물 단위 조회 (API 4.9~4.11)
CREATE INDEX ix_rent_building_date ON core.rent (building_id, deal_date);

-- ===== 한글 주석 =====
COMMENT ON TABLE  core.rent                   IS '전월세 정제 (아파트·연립다세대·오피스텔 통합). (주거 유형, 시군구, 계약년월) 단위로 delete -> insert 교체';
COMMENT ON COLUMN core.rent.rent_id           IS '전월세 거래 ID';
COMMENT ON COLUMN core.rent.building_id       IS '건물 ID';
COMMENT ON COLUMN core.rent.house_type        IS '주거 유형 (APT/VILLA/OFFICETEL, 수집 API 종류로 결정. 건물과 같은 값)';
COMMENT ON COLUMN core.rent.sgg_cd            IS '시군구코드';
COMMENT ON COLUMN core.rent.umd_nm            IS '법정동명';
COMMENT ON COLUMN core.rent.bjd_cd            IS '법정동코드 10자리 (시군구+법정동명으로 매칭, 실패 시 NULL)';
COMMENT ON COLUMN core.rent.deal_ym           IS '계약년월 YYYYMM (수집 단위)';
COMMENT ON COLUMN core.rent.deal_date         IS '계약일자';
COMMENT ON COLUMN core.rent.rent_type         IS '임대 유형 (JEONSE: 전세 = 월세 0, WOLSE: 월세)';
COMMENT ON COLUMN core.rent.deposit           IS '보증금 (만원)';
COMMENT ON COLUMN core.rent.monthly_rent      IS '월세 (만원, 전세는 0)';
COMMENT ON COLUMN core.rent.exclu_use_ar      IS '전용면적 (㎡, 소수 둘째 자리 반올림)';
COMMENT ON COLUMN core.rent.floor             IS '층';
COMMENT ON COLUMN core.rent.build_year        IS '건축년도';
COMMENT ON COLUMN core.rent.contract_type     IS '계약구분 (NEW: 신규, RENEWAL: 갱신, 원본 공백이면 NULL)';
COMMENT ON COLUMN core.rent.contract_start_ym IS '계약 시작 년월 YYYYMM (원본 contractTerm 앞부분)';
COMMENT ON COLUMN core.rent.contract_end_ym   IS '계약 종료 년월 YYYYMM (원본 contractTerm 뒷부분)';
COMMENT ON COLUMN core.rent.is_rr_right_used  IS '갱신요구권 사용 여부 (사용=TRUE, 계약구분 있고 미사용=FALSE, 정보 없음=NULL)';
COMMENT ON COLUMN core.rent.pre_deposit       IS '종전계약 보증금 (만원)';
COMMENT ON COLUMN core.rent.pre_monthly_rent  IS '종전계약 월세 (만원)';
COMMENT ON COLUMN core.rent.collect_job_id    IS '출처 수집 job ID';
COMMENT ON COLUMN core.rent.raw_id            IS '출처 원본 행 ID (원본 테이블은 job 의 api_type 으로 결정. raw 보존 정책으로 삭제될 수 있어 FK 미설정)';
COMMENT ON COLUMN core.rent.loaded_at         IS '적재 시각';
