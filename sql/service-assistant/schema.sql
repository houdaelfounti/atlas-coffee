-- service-assistant schema (embedded H2 in MySQL mode, owned only by this service): support tickets.

CREATE TABLE IF NOT EXISTS t_ticket (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_no       VARCHAR(32)   NOT NULL,
    user_id         BIGINT        NOT NULL,
    username        VARCHAR(50)   COMMENT 'Snapshot from service-user when the ticket was opened',
    order_no        VARCHAR(32)   COMMENT 'Optional: the customer order it is about (checked to be theirs)',
    subject         VARCHAR(100)  NOT NULL,
    status          VARCHAR(20)   NOT NULL COMMENT 'OPEN (waiting for staff), ANSWERED (waiting for the customer), CLOSED',
    customer_unread BOOLEAN       NOT NULL DEFAULT FALSE COMMENT 'A staff reply the customer has not seen yet',
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_ticket_no UNIQUE (ticket_no)
);
CREATE INDEX IF NOT EXISTS idx_ticket_user ON t_ticket (user_id);
CREATE INDEX IF NOT EXISTS idx_ticket_status ON t_ticket (status);

CREATE TABLE IF NOT EXISTS t_ticket_message (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_id   BIGINT        NOT NULL,
    author      VARCHAR(20)   NOT NULL COMMENT 'CUSTOMER or STAFF',
    author_name VARCHAR(50),
    body        VARCHAR(1000) NOT NULL,
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_message_ticket ON t_ticket_message (ticket_id);
