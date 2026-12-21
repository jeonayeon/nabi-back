-- 플래너 크레딧 정책 (feature_policy). 코드는 service/plan/PlanCreditServiceImpl.java와 같아야 함
-- AI_PLANNER_SAVE  : 플랜을 저장할 때 1번
-- AI_SUGGEST_STUDY : AI 제안 하나의 개념 카드를 처음 만들 때 1번 (예제 문제 포함)
-- 2026-12-19 로컬 DB에만 실행함. 공용 DB에는 팀원과 코드·금액을 맞춘 뒤 실행할 것
--   이 두 행이 없는 DB에서는 플랜 만들기와 새 제안 학습이 막힘
-- 이미 있는 행은 건드리지 않음 (금액을 바꾼 뒤 다시 실행해도 덮어쓰지 않게)

INSERT IGNORE INTO feature_policy (feature_code, name, free_enabled, premium_enabled, is_enabled, unit, credit_cost, updated_at) VALUES
  ('AI_PLANNER_SAVE',  'AI 플랜 저장',      FALSE, TRUE, TRUE, 'REQUEST', 50,  NOW()),
  ('AI_SUGGEST_STUDY', 'AI 제안 학습 세트', FALSE, TRUE, TRUE, 'REQUEST', 700, NOW());
