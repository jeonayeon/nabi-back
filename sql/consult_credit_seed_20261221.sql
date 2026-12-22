-- [입시 크레딧] 입시 상담 AI 크레딧 정책 - 공유 DB에 한 번 실행 (여러 번 실행해도 결과 같음)
-- 기준: 1C = 실제 AI 비용 1원. 받는 금액 = 평균 × 약 1.25를 깔끔한 숫자로 올림 (ai_call_log 실제 비용)
--   상담 시작(첫 답변)   평균 649 · 최대 755 → 800C   ← 원래 있던 AI_ADMISSION 그대로 씀 (금액만 바꿈)
--   대화 - 표 없음       평균  71            →  90C   AI_CONSULT_CHAT
--   대화 - 표 있음       평균 566 · 최대 608 → 700C = 기본 90 + 표 추가 610 (AI_CONSULT_CHAT_TABLE)
--   상담 끝내기(요약)    55                  →  70C   AI_CONSULT_SUMMARY
--   로드맵 만들기        1 (Haiku)           →   5C   AI_CONSULT_ROADMAP (최소 금액)
-- 대화는 기본 90C + 표 추가 610C를 같이 선차감 → 답에 표가 없으면 610C만 돌려줌 (ConsultCreditService.reserveChat · settleChat)
-- 단위 REQUEST = 한 번에 1회 차감 · 입시 상담은 프리미엄 전용

-- 1. 상담 시작 - 이미 있는 AI_ADMISSION 줄의 금액 · 단위 · 프리미엄 사용만 맞춤 (이름 · 무료 설정은 그대로)
UPDATE feature_policy
SET credit_cost = 800, unit = 'REQUEST', premium_enabled = 1, is_enabled = 1, updated_at = NOW(6)
WHERE feature_code = 'AI_ADMISSION';

-- 2. 대화 기본 · 표 추가분 · 요약 · 로드맵 - 없던 줄이라 새로 넣음 (이미 있으면 금액 · 이름만 갱신)
INSERT INTO feature_policy
  (feature_code, name, credit_cost, free_enabled, free_limit, is_enabled, limit_period, premium_enabled, premium_limit, unit, updated_at)
VALUES
  ('AI_CONSULT_CHAT',       '입시 상담 대화',           90, 0, NULL, 1, NULL, 1, NULL, 'REQUEST', NOW(6)),
  ('AI_CONSULT_CHAT_TABLE', '입시 상담 대화 표 추가분',  610, 0, NULL, 1, NULL, 1, NULL, 'REQUEST', NOW(6)),
  ('AI_CONSULT_SUMMARY',    '입시 상담 요약',           70, 0, NULL, 1, NULL, 1, NULL, 'REQUEST', NOW(6)),
  ('AI_CONSULT_ROADMAP',    '입시 로드맵 만들기',        5, 0, NULL, 1, NULL, 1, NULL, 'REQUEST', NOW(6))
ON DUPLICATE KEY UPDATE credit_cost = VALUES(credit_cost), unit = VALUES(unit), name = VALUES(name), updated_at = NOW(6);

-- 확인: 5줄 (AI_ADMISSION 800 · AI_CONSULT_CHAT 90 · AI_CONSULT_CHAT_TABLE 610 · AI_CONSULT_SUMMARY 70 · AI_CONSULT_ROADMAP 5)
SELECT feature_code, name, credit_cost, unit, premium_enabled FROM feature_policy
WHERE feature_code = 'AI_ADMISSION' OR feature_code LIKE 'AI_CONSULT%';
