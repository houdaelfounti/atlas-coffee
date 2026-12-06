-- service-user seed data. Idempotent: uses INSERT IGNORE / ON DUPLICATE KEY UPDATE so it is safe to run twice.
USE atlas_user;

-- Password for every seed user is: 123456  (BCrypt hash below)
SET @pwd = '$2a$10$727VA52Kn4v0mxg3x1NZGOHwuEqA0bjwX0aPWTJYVEyIS2CGKRSBu';

INSERT INTO t_user (id, username, password, role, status, wallet_balance, phone) VALUES
(1, 'alice',   @pwd, 'CUSTOMER', 'ACTIVE', 200.00, '13800000001'),
(2, 'bob',     @pwd, 'CUSTOMER', 'ACTIVE', 100.00, '13800000002'),
(3, 'charlie', @pwd, 'CUSTOMER', 'FROZEN',  50.00, '13800000003'),
(4, 'barista', @pwd, 'BARISTA',   'ACTIVE',   0.00, '13800000004')
ON DUPLICATE KEY UPDATE
    username = VALUES(username),
    password = VALUES(password),
    role     = VALUES(role),
    status   = VALUES(status),
    wallet_balance = VALUES(wallet_balance),
    phone    = VALUES(phone);

-- Three coupons for alice (id=1): one valid, one expired, one with a high minimum spend.
INSERT INTO t_coupon (id, user_id, code, discount_amount, min_spend, expire_time, status) VALUES
(1, 1, 'WELCOME10', 10.00,  30.00, DATE_ADD(NOW(), INTERVAL 30 DAY),  'UNUSED'),
(2, 1, 'OLD5',       5.00,  20.00, DATE_SUB(NOW(), INTERVAL 1 DAY),   'UNUSED'),
(3, 1, 'BIG30',     30.00, 200.00, DATE_ADD(NOW(), INTERVAL 30 DAY),  'UNUSED')
ON DUPLICATE KEY UPDATE
    code = VALUES(code),
    discount_amount = VALUES(discount_amount),
    min_spend = VALUES(min_spend),
    expire_time = VALUES(expire_time),
    status = VALUES(status);
