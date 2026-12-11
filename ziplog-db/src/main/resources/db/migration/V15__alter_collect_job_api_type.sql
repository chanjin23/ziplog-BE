-- SDD-002 D2: 수집 API 를 2종 → 6종 (아파트·연립다세대·오피스텔 × 매매·전월세)
ALTER TABLE raw.collect_job DROP CONSTRAINT collect_job_api_type_check;

ALTER TABLE raw.collect_job
    ADD CONSTRAINT collect_job_api_type_check
        CHECK (api_type IN ('APT_TRADE', 'APT_RENT', 'RH_TRADE', 'RH_RENT', 'OFFI_TRADE', 'OFFI_RENT'));

-- ===== 한글 주석 =====
COMMENT ON TABLE raw.collect_job                                        IS '수집 단위 로그. 단위 = (API 종류 6종, 시군구, 계약년월), 1 job = 1 스냅샷';
COMMENT ON COLUMN raw.collect_job.api_type                              IS 'API 종류 (APT_TRADE/APT_RENT: 아파트 매매/전월세, RH_TRADE/RH_RENT: 연립다세대 매매/전월세, OFFI_TRADE/OFFI_RENT: 오피스텔 매매/전월세)';
