-- SDD-002 D3·D7·D8·D12: 주거 유형 통합 매매 정제 (core.apt_trade 대체)
CREATE TABLE core.trade (
    trade_id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    building_id         BIGINT        NOT NULL REFERENCES core.building (building_id),
    house_type          VARCHAR(10)   NOT NULL CHECK (house_type IN ('APT', 'VILLA', 'OFFICETEL')),
    sgg_cd              VARCHAR(5)    NOT NULL,
    umd_nm              VARCHAR(50)   NOT NULL,
    bjd_cd              VARCHAR(10)   REFERENCES core.legal_dong (bjd_cd),
    deal_ym             VARCHAR(6)    NOT NULL,
    deal_date           DATE          NOT NULL,
    deal_amount         BIGINT        NOT NULL,
    exclu_use_ar        NUMERIC(8, 2) NOT NULL,
    floor               SMALLINT,
    build_year          SMALLINT,
    dealing_gbn         VARCHAR(10),
    sler_gbn            VARCHAR(10),
    buyer_gbn           VARCHAR(10),
    estate_agent_sgg_nm VARCHAR(200),
    rgst_date           DATE,
    is_canceled         BOOLEAN       NOT NULL,
    cancel_date         DATE,
    apt_dong            VARCHAR(20),
    is_land_leasehold   BOOLEAN,
    collect_job_id      BIGINT        NOT NULL,
    raw_id              BIGINT        NOT NULL,
    loaded_at           TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- 구 단위 조회 + 단위 (house_type, 구, 월) 교체 시 deal_date 범위 조건
CREATE INDEX ix_trade_sgg_date      ON core.trade (sgg_cd, deal_date);
-- 동 단위 조회 (API 4.5~4.8, 4.12)
CREATE INDEX ix_trade_bjd_date      ON core.trade (bjd_cd, deal_date);
-- 건물 단위 조회 (API 4.9~4.11)
CREATE INDEX ix_trade_building_date ON core.trade (building_id, deal_date);

-- ===== 한글 주석 =====
COMMENT ON TABLE core.trade                                             IS '매매 정제 (아파트·연립다세대·오피스텔 통합). (주거 유형, 시군구, 계약년월) 단위로 delete -> insert 교체';
COMMENT ON COLUMN core.trade.trade_id                                   IS '매매 거래 ID';
COMMENT ON COLUMN core.trade.building_id                                IS '건물 ID';
COMMENT ON COLUMN core.trade.house_type                                 IS '주거 유형 (APT/VILLA/OFFICETEL, 수집 API 종류로 결정. 건물과 같은 값)';
COMMENT ON COLUMN core.trade.sgg_cd                                     IS '시군구코드';
COMMENT ON COLUMN core.trade.umd_nm                                     IS '법정동명';
COMMENT ON COLUMN core.trade.bjd_cd                                     IS '법정동코드 10자리 (시군구+법정동명으로 매칭, 실패 시 NULL)';
COMMENT ON COLUMN core.trade.deal_ym                                    IS '계약년월 YYYYMM (수집 단위)';
COMMENT ON COLUMN core.trade.deal_date                                  IS '계약일자';
COMMENT ON COLUMN core.trade.deal_amount                                IS '거래금액 (만원)';
COMMENT ON COLUMN core.trade.exclu_use_ar                               IS '전용면적 (㎡, 소수 둘째 자리 반올림)';
COMMENT ON COLUMN core.trade.floor                                      IS '층';
COMMENT ON COLUMN core.trade.build_year                                 IS '건축년도';
COMMENT ON COLUMN core.trade.dealing_gbn                                IS '거래유형 (중개거래/직거래)';
COMMENT ON COLUMN core.trade.sler_gbn                                   IS '매도자 구분';
COMMENT ON COLUMN core.trade.buyer_gbn                                  IS '매수자 구분';
COMMENT ON COLUMN core.trade.estate_agent_sgg_nm                        IS '중개사소재지';
COMMENT ON COLUMN core.trade.rgst_date                                  IS '등기일자 (아파트·연립다세대만 제공)';
COMMENT ON COLUMN core.trade.is_canceled                                IS '해제 여부 (원본 cdealType = O)';
COMMENT ON COLUMN core.trade.cancel_date                                IS '해제사유발생일';
COMMENT ON COLUMN core.trade.apt_dong                                   IS '동 (아파트만 제공)';
COMMENT ON COLUMN core.trade.is_land_leasehold                          IS '토지임대부 아파트 여부 (아파트만 제공, 그 외 NULL)';
COMMENT ON COLUMN core.trade.collect_job_id                             IS '출처 수집 job ID';
COMMENT ON COLUMN core.trade.raw_id                                     IS '출처 원본 행 ID (원본 테이블은 job 의 api_type 으로 결정. raw 보존 정책으로 삭제될 수 있어 FK 미설정)';
COMMENT ON COLUMN core.trade.loaded_at                                  IS '적재 시각';
