-- MariaDB 수동 검토용. 애플리케이션에서 실행하지 않는다.
-- 실행 승인 전에는 아래 조회문도 별도로 검토한다. DDL은 자동 커밋되므로 백업 후 단독 적용한다.
SELECT type, duration_months, price, monthly_credits, is_use FROM membership
ORDER BY type, duration_months;
SHOW CREATE TABLE membership_history;
SHOW CREATE TABLE membership_user;
SHOW CREATE TABLE card;
SHOW CREATE TABLE credit_balance;
SELECT order_no, COUNT(*) FROM membership_history GROUP BY order_no HAVING COUNT(*) > 1;
SELECT member_id, period_start, COUNT(*) FROM credit_balance
GROUP BY member_id, period_start HAVING COUNT(*) > 1;

-- 아래 ALTER는 실제 컬럼 타입 및 기존 FK와 인덱스를 확인한 뒤 필요한 항목만 실행한다.
-- 결제 승인 전과 실패한 주문은 이용권이 없어야 한다.
-- membership_user_id의 기존 타입이 BIGINT UNSIGNED인 경우 아래 BIGINT도 BIGINT UNSIGNED로 변경한다.
ALTER TABLE membership_history MODIFY membership_user_id BIGINT NULL;

-- 중복이 없고 동일한 인덱스가 없을 때만 적용한다. 기존 idempotency_key UNIQUE도 확인한다.
ALTER TABLE membership_history ADD UNIQUE KEY uq_toss_order_no (order_no);
ALTER TABLE membership_history ADD KEY ix_toss_pending (member_id, pay_type, status, type);
ALTER TABLE credit_balance ADD UNIQUE KEY uq_member_credit_period (member_id, period_start);

-- 회원 ID 타입은 실제 member.member_id와 일치시킨다.
CREATE TABLE toss_test_customer (
    member_id BIGINT NOT NULL PRIMARY KEY,
    customer_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
    CONSTRAINT fk_toss_customer_member FOREIGN KEY (member_id) REFERENCES member(member_id)
) ENGINE=InnoDB;

CREATE TABLE toss_test_registration (
    request_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL PRIMARY KEY,
    member_id BIGINT NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    auth_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL UNIQUE,
    KEY ix_toss_request_member_expiry (member_id, expires_at),
    CONSTRAINT fk_toss_registration_customer FOREIGN KEY (member_id) REFERENCES toss_test_customer(member_id)
) ENGINE=InnoDB;

-- 적용 전 확인
-- membership_history.pay_type은 TOSS_TEST, type은 PURCHASE/RENEWAL/REFUND,
-- status는 PENDING/SUCCESS/FAILED/CANCELED를 수용해야 한다.
-- membership_user.status는 기존 SUCCESS/CANCEL을 사용한다.
-- card.billing_key_encrypted는 TEXT, default_member_id는 기존 생성 열 및 UNIQUE 제약을 확인한다.
-- 운영 집계에서 pay_type NOT IN ('TEST','TOSS_TEST') 적용 여부를 확인한다.
-- 기존 회원, 상품, 결제, 크레딧 데이터는 갱신하거나 삭제하지 않는다.
