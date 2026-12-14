-- SDD-003 D22: core 반영 건수. loaded_count - core_loaded_count = 변환 불가로 core 에 넣지 않은 행
ALTER TABLE raw.collect_job ADD COLUMN core_loaded_count INTEGER;

-- ===== 한글 주석 =====
COMMENT ON COLUMN raw.collect_job.core_loaded_count IS 'core 적재 건수. NULL 이면 미반영이거나, 단위의 최신 job 이 아니라 반영 표시만 한 job';
