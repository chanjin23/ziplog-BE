-- SDD-002 D9·D10: 주거 유형 통합 core 로 바꾸기 위해 아파트 전용 mart·core 를 지운다
-- core 데이터는 옮기지 않는다. raw 가 남아 있으므로 다음 정제 배치가 raw 에서 다시 적재한다
-- mart 스키마는 남긴다 (집계 테이블이 필요해지면 다시 쓴다)

DROP TABLE mart.trade_monthly_sgg;
DROP TABLE mart.trade_monthly_umd;
DROP TABLE mart.trade_monthly_complex;
DROP TABLE mart.rent_monthly_sgg;
DROP TABLE mart.rent_monthly_umd;
DROP TABLE mart.rent_monthly_complex;

DROP TABLE core.apt_trade;
DROP TABLE core.apt_rent;
DROP TABLE core.apt_complex;

-- 기존 수집 job 을 core 미반영 상태로 되돌려 통합 core 로 다시 적재되게 한다
UPDATE raw.collect_job
SET core_applied_at = NULL
WHERE core_applied_at IS NOT NULL;
