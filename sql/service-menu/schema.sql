-- service-menu schema (embedded H2 in MySQL mode, owned only by this service).
-- Every customer-facing text has an English and a Chinese column; the API returns both and the
-- front end picks one, so switching the language needs no new request and the cache holds one entry.

CREATE TABLE IF NOT EXISTS t_category (
    code       VARCHAR(20) PRIMARY KEY,
    name_en    VARCHAR(50) NOT NULL,
    name_zh    VARCHAR(50) NOT NULL,
    sort_order INT         NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS t_drink (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    category    VARCHAR(20)   NOT NULL COMMENT 't_category.code',
    name_en     VARCHAR(100)  NOT NULL,
    name_zh     VARCHAR(100)  NOT NULL,
    desc_en     VARCHAR(300),
    desc_zh     VARCHAR(300),
    image       VARCHAR(30)   COMMENT 'Art key; the front end draws the picture, there are no image files',
    tags        VARCHAR(100)  COMMENT 'Comma-separated, e.g. NEW,BEST_SELLER',
    price       DECIMAL(10,2) NOT NULL COMMENT 'Base price; chosen options add their price_delta',
    stock       INT           NOT NULL DEFAULT 0 COMMENT 'Items left today, whatever the options',
    on_sale     BOOLEAN       NOT NULL DEFAULT TRUE,
    season      VARCHAR(20)   COMMENT 'NULL = all year; e.g. CHRISTMAS = on sale only while service-promo runs that season',
    sort_order  INT           NOT NULL DEFAULT 0,
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Customisation, e.g. SIZE (Medium / Large +4), TEMP (Iced / Hot), MILK (Whole / Oat +3).
CREATE TABLE IF NOT EXISTS t_option_group (
    code       VARCHAR(20) PRIMARY KEY,
    name_en    VARCHAR(50) NOT NULL,
    name_zh    VARCHAR(50) NOT NULL,
    sort_order INT         NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS t_option_value (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    group_code  VARCHAR(20)   NOT NULL,
    code        VARCHAR(20)   NOT NULL,
    name_en     VARCHAR(50)   NOT NULL,
    name_zh     VARCHAR(50)   NOT NULL,
    price_delta DECIMAL(10,2) NOT NULL DEFAULT 0,
    sort_order  INT           NOT NULL DEFAULT 0,
    CONSTRAINT uk_option_value UNIQUE (group_code, code)
);

-- Which groups a drink offers, which of their values, and the value used when the customer picks none.
CREATE TABLE IF NOT EXISTS t_drink_option (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    drink_id     BIGINT       NOT NULL,
    group_code   VARCHAR(20)  NOT NULL,
    value_codes  VARCHAR(100) NOT NULL COMMENT 'Allowed t_option_value codes, comma-separated',
    default_code VARCHAR(20)  NOT NULL,
    CONSTRAINT uk_drink_option UNIQUE (drink_id, group_code)
);
