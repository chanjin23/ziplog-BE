-- SDD-002 D3·D5: 주거 유형 통합 건물 마스터 (core.apt_complex 대체)
CREATE TABLE core.building (
    building_id   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    house_type    VARCHAR(10)  NOT NULL CHECK (house_type IN ('APT', 'VILLA', 'OFFICETEL')),
    sgg_cd        VARCHAR(5)   NOT NULL REFERENCES core.region (sgg_cd),
    umd_nm        VARCHAR(50)  NOT NULL,
    bjd_cd        VARCHAR(10)  REFERENCES core.legal_dong (bjd_cd),
    jibun         VARCHAR(50)  NOT NULL,
    building_nm   VARCHAR(100) NOT NULL,
    apt_seq       VARCHAR(20)  UNIQUE,
    build_year    SMALLINT,
    road_nm       VARCHAR(100),
    first_seen_ym VARCHAR(6)   NOT NULL,
    last_seen_ym  VARCHAR(6)   NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_building_natural UNIQUE (house_type, sgg_cd, umd_nm, jibun, building_nm)
);

-- 동의 건물 목록 (API 4.8)
CREATE INDEX ix_building_bjd ON core.building (bjd_cd);

-- ===== 한글 주석 =====
COMMENT ON TABLE core.building                                          IS '건물 마스터 (아파트·연립다세대·오피스텔 통합). 자연키 (주거 유형, 시군구, 법정동명, 지번, 건물명)';
COMMENT ON COLUMN core.building.building_id                             IS '건물 ID (API buildingId)';
COMMENT ON COLUMN core.building.house_type                              IS '주거 유형 (APT: 아파트, VILLA: 연립다세대, OFFICETEL: 오피스텔)';
COMMENT ON COLUMN core.building.sgg_cd                                  IS '시군구코드';
COMMENT ON COLUMN core.building.umd_nm                                  IS '법정동명';
COMMENT ON COLUMN core.building.bjd_cd                                  IS '법정동코드 10자리 (시군구+법정동명으로 매칭, 실패 시 NULL)';
COMMENT ON COLUMN core.building.jibun                                   IS '지번 (없으면 빈 문자열)';
COMMENT ON COLUMN core.building.building_nm                             IS '건물명 (원본 aptNm / mhouseNm / offiNm, trim)';
COMMENT ON COLUMN core.building.apt_seq                                 IS '단지 일련번호 (아파트 전월세 API 에만 존재, 아파트 전월세 적재 시 채움)';
COMMENT ON COLUMN core.building.build_year                              IS '건축년도 (최초 관측값)';
COMMENT ON COLUMN core.building.road_nm                                 IS '도로명주소 (아파트 전월세 API 에서 채움)';
COMMENT ON COLUMN core.building.first_seen_ym                           IS '최초 거래 관측 년월 YYYYMM';
COMMENT ON COLUMN core.building.last_seen_ym                            IS '최근 거래 관측 년월 YYYYMM';
COMMENT ON COLUMN core.building.created_at                              IS '등록 시각';
COMMENT ON COLUMN core.building.updated_at                              IS '수정 시각';
