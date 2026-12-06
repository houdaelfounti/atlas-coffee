CREATE TABLE IF NOT EXISTS t_drink (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    image_url   VARCHAR(500),
    category    VARCHAR(50)  NOT NULL,
    size        VARCHAR(10)  NOT NULL,
    price       DECIMAL(10,2) NOT NULL,
    stock       INT          NOT NULL DEFAULT 0,
    on_sale     BOOLEAN      NOT NULL DEFAULT TRUE,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);
