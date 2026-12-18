-- 플래너 AI 호출 기록용 기능 코드 (ai_call_log.ai_fn_id → feature_policy.feature_code)
-- 코드는 src/main/java/com/nabi/service/plan/PlanAiFeature.java와 같아야 함
-- 한도·크레딧은 쓰지 않아서 비워 둠. 공용 DB에 맞춰 코드를 바꾸면 이 파일과 PlanAiFeature를 같이 고칠 것
-- 2026-12-17 로컬 DB에만 실행함. 공용 DB에는 아직 실행 안 함

INSERT INTO feature_policy (feature_code, name, free_enabled, premium_enabled, is_enabled, updated_at) VALUES
  ('PLAN_INPUT',     '플랜 입력 돕기',     TRUE, TRUE, TRUE, NOW()),
  ('PLAN_MAKE',      '플랜 초안 만들기',   TRUE, TRUE, TRUE, NOW()),
  ('PLAN_SUGGEST',   'AI 학습 제안',       TRUE, TRUE, TRUE, NOW()),
  ('PLAN_STUDY',     '학습 제안 학습',     TRUE, TRUE, TRUE, NOW()),
  ('PLAN_WEEKCHECK', '주간 점검',          TRUE, TRUE, TRUE, NOW())
ON DUPLICATE KEY UPDATE name = VALUES(name);
