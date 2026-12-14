-- Schema owned by service-user (wallet + coupons).
-- service-menu and service-order keep their own embedded H2 databases.
CREATE DATABASE IF NOT EXISTS atlas_user
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
