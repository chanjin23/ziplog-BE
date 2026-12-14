-- 동 검색 픽스처: 기준일 2026-12-01 (KST) → 추이 기간 2024-12 ~ 2026-11
-- 역삼동 2건(매매 1 + 갱신 전세 1, 해제·기간 밖 제외), 개포동 3건(전월세)
INSERT INTO raw.collect_job (collect_job_id, api_type, lawd_cd, deal_ymd, status, core_applied_at)
OVERRIDING SYSTEM VALUE
VALUES (9001, 'APT_TRADE', '11680', '202611', 'SUCCESS', '2026-12-01 10:00:00+09');

INSERT INTO core.building (building_id, house_type, sgg_cd, umd_nm, bjd_cd, jibun, building_nm, first_seen_ym, last_seen_ym)
OVERRIDING SYSTEM VALUE
VALUES (9101, 'APT', '11680', '역삼동', '1168010100', '1', '역삼테스트', '202501', '202611')
     , (9102, 'VILLA', '11680', '개포동', '1168010300', '2', '개포테스트', '202501', '202611');

INSERT INTO core.trade (building_id, house_type, sgg_cd, umd_nm, bjd_cd, deal_ym, deal_date, deal_amount, exclu_use_ar
                      , is_canceled, collect_job_id, raw_id)
VALUES (9101, 'APT', '11680', '역삼동', '1168010100', '202611', '2026-11-30', 100000, 84.00, false, 9001, 1)
     , (9101, 'APT', '11680', '역삼동', '1168010100', '202611', '2026-11-15', 100000, 84.00, true,  9001, 2)
     , (9101, 'APT', '11680', '역삼동', '1168010100', '202411', '2024-11-30', 100000, 84.00, false, 9001, 3);

INSERT INTO core.rent (building_id, house_type, sgg_cd, umd_nm, bjd_cd, deal_ym, deal_date, rent_type, deposit, monthly_rent
                     , exclu_use_ar, contract_type, collect_job_id, raw_id)
VALUES (9101, 'APT',   '11680', '역삼동', '1168010100', '202412', '2024-12-01', 'JEONSE', 50000, 0,  84.00, 'RENEWAL', 9001, 4)
     , (9102, 'VILLA', '11680', '개포동', '1168010300', '202601', '2026-01-10', 'JEONSE', 20000, 0,  40.00, NULL,      9001, 5)
     , (9102, 'VILLA', '11680', '개포동', '1168010300', '202602', '2026-02-10', 'WOLSE',  1000,  60, 40.00, 'NEW',     9001, 6)
     , (9102, 'VILLA', '11680', '개포동', '1168010300', '202603', '2026-03-10', 'WOLSE',  2000,  50, 40.00, 'NEW',     9001, 7);
