-- service-promo schema (embedded H2 in MySQL mode, owned only by this service).
-- The event calendar itself is configuration (application.yml, overridden live by Nacos Config);
-- only what customers did is stored here.

CREATE TABLE IF NOT EXISTS t_advent_door (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT        NOT NULL,
    event_code  VARCHAR(40)   NOT NULL COMMENT 'e.g. CHRISTMAS_2026',
    door_day    INT           NOT NULL COMMENT '1 = the first day of the event',
    door_date   DATE          NOT NULL,
    beans       INT           NOT NULL DEFAULT 0 COMMENT 'Bonus beans given',
    coupon_code VARCHAR(50)   COMMENT 'Coupon given, if any',
    coupon_id   BIGINT        COMMENT 'The coupon service-user created',
    open_time   DATETIME      NOT NULL,
    -- Each door opens once per customer and event: a second click hits this key.
    CONSTRAINT uk_advent_door UNIQUE (user_id, event_code, door_day)
);
