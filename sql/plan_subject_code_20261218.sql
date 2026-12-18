-- 플래너 데이터의 과목 코드를 새 코드로 옮긴다 (2026-12-18, subject 표가 KOR·ENG → KOREAN·ENGLISH로 바뀜)
-- 플래너 표만 다룬다. 오답노트·문제풀이·시험 일정 같은 팀원 표는 표 주인이 옮긴다.
-- 실행 전에 아래 SELECT로 대상 수를 먼저 본다.

-- 확인
SELECT 'subject_plan' t, subject_code, COUNT(*) n FROM subject_plan WHERE subject_code IN ('KOR', 'ENG') GROUP BY subject_code
UNION ALL SELECT 'member_study_pace', subject_code, COUNT(*) FROM member_study_pace WHERE subject_code IN ('KOR', 'ENG') GROUP BY subject_code
UNION ALL SELECT 'plan.ratio_pct', NULL, COUNT(*) FROM plan WHERE ratio_pct LIKE '%"KOR"%' OR ratio_pct LIKE '%"ENG"%' OR ai_ratio_pct LIKE '%"KOR"%' OR ai_ratio_pct LIKE '%"ENG"%'
UNION ALL SELECT 'plan_week_check', NULL, COUNT(*) FROM plan_week_check WHERE proposals LIKE '%"KOR"%' OR proposals LIKE '%"ENG"%' OR result LIKE '%"KOR"%' OR result LIKE '%"ENG"%';

-- 옮기기
START TRANSACTION;

UPDATE subject_plan SET subject_code = 'KOREAN' WHERE subject_code = 'KOR';
UPDATE subject_plan SET subject_code = 'ENGLISH' WHERE subject_code = 'ENG';

UPDATE member_study_pace SET subject_code = 'KOREAN' WHERE subject_code = 'KOR';
UPDATE member_study_pace SET subject_code = 'ENGLISH' WHERE subject_code = 'ENG';

-- JSON 안의 과목 코드 키·값 ("KOR" → "KOREAN")
UPDATE plan SET
    ratio_pct    = REPLACE(REPLACE(ratio_pct,    '"KOR"', '"KOREAN"'), '"ENG"', '"ENGLISH"'),
    ai_ratio_pct = REPLACE(REPLACE(ai_ratio_pct, '"KOR"', '"KOREAN"'), '"ENG"', '"ENGLISH"')
WHERE ratio_pct LIKE '%"KOR"%' OR ratio_pct LIKE '%"ENG"%' OR ai_ratio_pct LIKE '%"KOR"%' OR ai_ratio_pct LIKE '%"ENG"%';

UPDATE plan_week_check SET
    proposals = REPLACE(REPLACE(proposals, '"KOR"', '"KOREAN"'), '"ENG"', '"ENGLISH"'),
    result    = REPLACE(REPLACE(result,    '"KOR"', '"KOREAN"'), '"ENG"', '"ENGLISH"')
WHERE proposals LIKE '%"KOR"%' OR proposals LIKE '%"ENG"%' OR result LIKE '%"KOR"%' OR result LIKE '%"ENG"%';

COMMIT;
