CREATE DATABASE IF NOT EXISTS campus_help
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE campus_help;

CREATE TABLE IF NOT EXISTS ticket (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(50) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    location VARCHAR(100) NOT NULL,
    student_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    assignee_id BIGINT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SHOW COLUMNS FROM ticket;
