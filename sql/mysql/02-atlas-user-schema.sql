-- service-user schema (shared MySQL used by both service-user instances)
USE atlas_user;

CREATE TABLE IF NOT EXISTS t_user (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    username       VARCHAR(50)  NOT NULL UNIQUE,
    password       VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL COMMENT 'CUSTOMER / BARISTA / ADMIN',
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / FROZEN',
    wallet_balance DECIMAL(10,2) NOT NULL DEFAULT 0,
    phone          VARCHAR(20),
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS t_coupon (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT       NOT NULL,
    code            VARCHAR(50)  NOT NULL,
    discount_amount DECIMAL(10,2) NOT NULL,
    min_spend       DECIMAL(10,2) NOT NULL,
    expire_time     DATETIME     NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'UNUSED' COMMENT 'UNUSED / USED / EXPIRED',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
