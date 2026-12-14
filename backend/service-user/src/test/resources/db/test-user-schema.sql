-- t_user and t_coupon for tests on H2 (the real ones are in sql/mysql/02-atlas-user-schema.sql, MySQL only).
CREATE TABLE IF NOT EXISTS t_user (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    username       VARCHAR(50)   NOT NULL UNIQUE,
    password       VARCHAR(100)  NOT NULL,
    role           VARCHAR(20)   NOT NULL,
    status         VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    wallet_balance DECIMAL(10,2) NOT NULL DEFAULT 0,
    phone          VARCHAR(20),
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS t_coupon (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT        NOT NULL,
    code            VARCHAR(50)   NOT NULL,
    discount_amount DECIMAL(10,2) NOT NULL,
    min_spend       DECIMAL(10,2) NOT NULL,
    expire_time     DATETIME      NOT NULL,
    status          VARCHAR(20)   NOT NULL DEFAULT 'UNUSED',
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
);
