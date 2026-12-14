-- Wallet top-ups. Run at every start like rewards-schema.sql: safe to repeat, MySQL 8 and H2 (MySQL mode).

-- One row per top-up. The unique (user_id, request_id) key makes each top-up request count once:
-- a double click or a retried request finds the first row and gets the same answer back.
CREATE TABLE IF NOT EXISTS t_wallet_topup (
    id            BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT        NOT NULL,
    request_id    VARCHAR(40)   NOT NULL,
    amount        DECIMAL(10,2) NOT NULL,
    bonus         DECIMAL(10,2) NOT NULL,
    balance_after DECIMAL(10,2),
    create_time   DATETIME      NOT NULL,
    CONSTRAINT uk_topup_user_request UNIQUE (user_id, request_id),
    INDEX idx_topup_user_time (user_id, create_time)
);
