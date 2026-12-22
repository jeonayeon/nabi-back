-- MySQL 8 검토용. 애플리케이션에서 자동 실행하지 않는다.
-- 무료 잔액 행 하나를 지정한다. 과거 지급/차감 내역과 금액은 그대로 유지한다.
ALTER TABLE credit_balance ADD COLUMN free_wallet BOOLEAN NULL,
  ADD UNIQUE INDEX uq_credit_member_free_wallet (member_id, free_wallet);
-- 운영 이력과 아래 후보 목록 대조 후 승인한 행에만 표식을 지정한다.
-- 현재 유료 회원도 전환 전 마지막 무료 잔액을 대조한다.
SELECT b.member_id, b.credit_balance_id, b.period_start, b.period_end, b.granted, b.balance
FROM credit_balance b ORDER BY b.member_id, b.period_start DESC;
-- 검토 완료한 회원·행 ID로 바인딩해 적용
UPDATE credit_balance SET free_wallet = TRUE
WHERE member_id = :verified_member AND credit_balance_id = :verified_free_balance;
-- 기존 외래키 및 이력 보존 확인
SELECT table_name, column_name, referenced_table_name, referenced_column_name
FROM information_schema.key_column_usage
WHERE table_schema = DATABASE()
  AND referenced_table_name IN ('feature_policy','credit_balance');

-- 지급 이력과 잔액이 없는 기존 회원은 정합성 검토 대상이다.
-- 첫 잔액 조회는 0C 행만 생성하며 지급 이력을 생성하지 않는다.
SELECT m.member_id FROM member m
WHERE NOT EXISTS (SELECT 1 FROM credit_balance b WHERE b.member_id=m.member_id);
-- 과거 프리미엄 잔액만 존재한다고 검토한 회원은 전환 전에 0C 행을 만든다.
INSERT INTO credit_balance(member_id,period_start,period_end,granted,balance,free_wallet,updated_at)
SELECT :reviewed_premium_only_member, NOW(6), '9999-12-31', 0, 0, TRUE, NOW(6)
WHERE NOT EXISTS (SELECT 1 FROM credit_balance
                  WHERE member_id=:reviewed_premium_only_member AND free_wallet=TRUE);
