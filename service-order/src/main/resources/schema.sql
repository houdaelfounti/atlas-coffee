-- service-order schema (embedded H2 in MySQL mode, owned only by this service).
-- Columns mirror com.atlas.order.entity.Order / OrderItem (snake_case <-> camelCase).

CREATE TABLE IF NOT EXISTS t_order (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no        VARCHAR(32)   NOT NULL,
    user_id         BIGINT        NOT NULL,
    store_id        BIGINT,
    status          VARCHAR(20)   NOT NULL COMMENT 'OrderStatus enum name',
    total_amount    DECIMAL(10,2) NOT NULL COMMENT 'Subtotal before discount',
    discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
    pay_amount      DECIMAL(10,2) NOT NULL COMMENT 'total_amount - discount_amount, never below 0',
    coupon_id       BIGINT,
    pickup_code     VARCHAR(8),
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    pay_time        DATETIME,
    -- When each later step happened: shown on the customer's step tracker.
    prepare_time    DATETIME,
    ready_time      DATETIME,
    pickup_time     DATETIME,
    refund_time     DATETIME,
    -- Atlas Rewards: beans credited for this order at pickup. NULL = not credited yet (the retry job
    -- tries again), 0 = nothing to credit (not a member, or nothing paid).
    beans_earned    INT,
    -- Event bonus recorded at payment (BR-19): 200 = double beans; NULL before payment (= 100).
    bean_boost      INT,
    -- Offers (BR-20 to BR-23), recorded when the order is placed. offer_discount comes off before the coupon
    -- (discount_amount); offers holds the combos applied (JSON) for the receipt.
    offer_discount  DECIMAL(10,2) NOT NULL DEFAULT 0,
    offers          VARCHAR(1000),
    -- A coupon the order earns for the next visit (JSON), issued at pickup to members: PENDING until then
    -- (and while service-user cannot be reached), GIVEN once issued, SKIPPED for a customer who is not a member.
    gift            VARCHAR(600),
    gift_state      VARCHAR(10),
    gift_coupon_id  BIGINT,
    -- Flash drops (BR-30 to BR-34): the run the order's cup came from (e.g. coconut:20261214:1500), NULL for a
    -- normal order. When the order is cancelled or refunded the cup goes back: DONE once service-flash took it,
    -- PENDING while it could not be reached (FlashReleaseJob retries).
    flash_drop      VARCHAR(64),
    flash_release   VARCHAR(10),
    CONSTRAINT uk_order_no UNIQUE (order_no)
);
CREATE INDEX IF NOT EXISTS idx_order_user ON t_order (user_id);
CREATE INDEX IF NOT EXISTS idx_order_status ON t_order (status);
-- BR-11: a pickup code is unique among active orders. Only PAID/PREPARING/READY orders hold one
-- (it is cleared at pickup and refund), and NULLs don't collide, so the database itself enforces uniqueness.
CREATE UNIQUE INDEX IF NOT EXISTS uk_order_pickup_code ON t_order (pickup_code);

CREATE TABLE IF NOT EXISTS t_order_item (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id      BIGINT        NOT NULL,
    drink_id      BIGINT        NOT NULL,
    drink_name    VARCHAR(100)  NOT NULL COMMENT 'Snapshot at order time (English)',
    drink_name_zh VARCHAR(100)  NOT NULL COMMENT 'Snapshot at order time (Chinese)',
    options       VARCHAR(2000) NOT NULL DEFAULT '[]' COMMENT 'JSON snapshot of the chosen options (names, surcharges)',
    price         DECIMAL(10,2) NOT NULL COMMENT 'Unit price snapshot from service-menu, options included',
    quantity      INT           NOT NULL,
    sub_total     DECIMAL(10,2) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_item_order ON t_order_item (order_id);
