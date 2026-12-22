-- MariaDB 검토용. 자동 실행하지 않음. 상품 관리 작업을 중단한 상태에서 단독 검토한다.
-- 기존 상품(비활성 포함)이 있으면 해당 기간은 건너뛴다. 가격·한도 불일치 시 별도 검토한다.
SELECT membership_id, type, duration_months, price, monthly_credits, is_use
FROM membership ORDER BY type, duration_months;

START TRANSACTION;

INSERT INTO membership
    (type, duration_months, price, features, monthly_credits, is_use, updated_at)
SELECT base.type, term.months, term.total_price, base.features, base.monthly_credits, TRUE, CURRENT_TIMESTAMP
FROM membership base
CROSS JOIN (
    SELECT 6 AS months, 108000 AS total_price
    UNION ALL SELECT 12, 198000
) term
WHERE base.type = 'PREMIUM' AND base.duration_months = 1 AND base.is_use = TRUE
  AND base.price = 19800 AND base.monthly_credits = 10000
  AND (SELECT COUNT(*) FROM membership
       WHERE type = 'PREMIUM' AND duration_months = 1 AND is_use = TRUE) = 1
  AND NOT EXISTS (
      SELECT 1 FROM membership existing
      WHERE existing.type = base.type AND existing.duration_months = term.months
  );

SELECT membership_id, type, duration_months, price, monthly_credits, is_use
FROM membership ORDER BY type, duration_months;

-- 검토 기본값은 롤백. 별도 승인 후에만 마지막 문장을 COMMIT으로 교체한다.
ROLLBACK;
