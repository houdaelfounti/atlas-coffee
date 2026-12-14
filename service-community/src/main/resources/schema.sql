-- service-community schema (embedded H2 in MySQL mode, owned only by this service): the coffee spaces'
-- members, posts, comments, likes and reports. The spaces themselves are configuration (atlas.community.spaces).
-- Likes and reports are one row per customer and post (unique key), and every count is counted from
-- these rows, so a double click or a retry can never count twice.

CREATE TABLE IF NOT EXISTS t_space_member (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    space_key   VARCHAR(40) NOT NULL,
    user_id     BIGINT      NOT NULL,
    join_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_member UNIQUE (space_key, user_id)
);

CREATE TABLE IF NOT EXISTS t_post (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    space_key     VARCHAR(40)   NOT NULL,
    author_id     BIGINT        NOT NULL,
    author_name   VARCHAR(50)   NOT NULL COMMENT 'Snapshot from service-user when the post was written',
    staff         BOOLEAN       NOT NULL DEFAULT FALSE COMMENT 'Written by a barista (shown with a staff badge)',
    body          VARCHAR(2000) NOT NULL DEFAULT '',
    drink         VARCHAR(2000) COMMENT 'Optional drink card (JSON): item, chosen options, names and price checked by service-menu',
    status        VARCHAR(10)   NOT NULL DEFAULT 'VISIBLE' COMMENT 'VISIBLE, HIDDEN (reports or staff), DELETED (by its author or staff)',
    hidden_reason VARCHAR(10)   COMMENT 'REPORTS or STAFF',
    hide_note     VARCHAR(200)  COMMENT 'Staff note when hiding',
    reviewed      BOOLEAN       NOT NULL DEFAULT FALSE COMMENT 'Staff decided to keep it: reports no longer hide it',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_post_space (space_key, id),
    INDEX idx_post_status (status)
);

CREATE TABLE IF NOT EXISTS t_comment (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    post_id     BIGINT        NOT NULL,
    author_id   BIGINT        NOT NULL,
    author_name VARCHAR(50)   NOT NULL,
    staff       BOOLEAN       NOT NULL DEFAULT FALSE,
    body        VARCHAR(1000) NOT NULL,
    status      VARCHAR(10)   NOT NULL DEFAULT 'VISIBLE' COMMENT 'VISIBLE or DELETED',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_comment_post (post_id)
);

CREATE TABLE IF NOT EXISTS t_post_like (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    post_id     BIGINT   NOT NULL,
    user_id     BIGINT   NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_like UNIQUE (post_id, user_id)
);

CREATE TABLE IF NOT EXISTS t_post_report (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    post_id     BIGINT      NOT NULL,
    user_id     BIGINT      NOT NULL,
    reason      VARCHAR(20) NOT NULL COMMENT 'SPAM, RUDE, OFF_TOPIC or OTHER',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_report UNIQUE (post_id, user_id)
);
