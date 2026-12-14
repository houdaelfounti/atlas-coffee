-- Atlas Rewards tables. service-user runs this script at every start (spring.sql.init.mode=always),
-- so an existing MySQL volume gets the tables without a manual migration. Every statement must stay
-- safe to repeat (IF NOT EXISTS) and must work on MySQL 8 and on H2 in MySQL mode (unit tests).

-- One row per customer who joined. beans = spendable balance; lifetime_beans = everything ever earned.
CREATE TABLE IF NOT EXISTS t_member (
    user_id        BIGINT   NOT NULL PRIMARY KEY,
    beans          INT      NOT NULL DEFAULT 0,
    lifetime_beans INT      NOT NULL DEFAULT 0,
    join_time      DATETIME NOT NULL,
    update_time    DATETIME NOT NULL
);

-- Every change to a balance, newest last. The unique (kind, ref_no) key makes each change happen once:
-- an order earns once (EARN, order number), the welcome bonus is given once (BONUS, welcome:<user>),
-- a redeem request is processed once (REDEEM, redeem:<user>:<request id>).
CREATE TABLE IF NOT EXISTS t_bean_ledger (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    kind        VARCHAR(20)  NOT NULL,
    beans       INT          NOT NULL,
    ref_no      VARCHAR(80)  NOT NULL,
    note        VARCHAR(120),
    coupon_id   BIGINT,
    create_time DATETIME     NOT NULL,
    CONSTRAINT uk_bean_kind_ref UNIQUE (kind, ref_no),
    INDEX idx_bean_user_time (user_id, create_time)
);
