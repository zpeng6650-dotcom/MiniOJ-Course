CREATE DATABASE IF NOT EXISTS minioj_course
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE minioj_course;

-- 题目、测试用例、提交的主外键与判题字段从原 MiniOJ 的核心表沿用。
CREATE TABLE IF NOT EXISTS app_user (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(32) NOT NULL UNIQUE,
    password_hash VARCHAR(96) NOT NULL,
    role ENUM('STUDENT','AUTHOR','REVIEWER') NOT NULL
);

CREATE TABLE IF NOT EXISTS problem (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(120) NOT NULL,
    content TEXT NOT NULL,
    difficulty TINYINT NOT NULL,
    time_limit_ms INT NOT NULL,
    memory_limit_kb INT NOT NULL,
    created_by BIGINT NOT NULL,
    status ENUM('DRAFT','PENDING','REJECTED','PUBLISHED') NOT NULL DEFAULT 'DRAFT',
    review_note VARCHAR(500),
    reviewed_by BIGINT,
    reviewed_at DATETIME,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_problem_status (status, id),
    KEY idx_problem_author (created_by, id),
    FOREIGN KEY (created_by) REFERENCES app_user(id),
    FOREIGN KEY (reviewed_by) REFERENCES app_user(id),
    CHECK (difficulty BETWEEN 1 AND 3),
    CHECK (time_limit_ms BETWEEN 1000 AND 10000),
    CHECK (memory_limit_kb BETWEEN 32768 AND 262144),
    CHECK (status <> 'REJECTED' OR (review_note IS NOT NULL AND CHAR_LENGTH(review_note) > 0))
);

CREATE TABLE IF NOT EXISTS test_case (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    problem_id BIGINT NOT NULL,
    input_data TEXT NOT NULL,
    expected_output TEXT NOT NULL,
    order_no INT NOT NULL,
    UNIQUE KEY uk_case_order (problem_id, order_no),
    FOREIGN KEY (problem_id) REFERENCES problem(id)
);

CREATE TABLE IF NOT EXISTS submission (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    problem_id BIGINT NOT NULL,
    language VARCHAR(20) NOT NULL DEFAULT 'JAVA',
    source_code TEXT NOT NULL,
    status ENUM('PENDING','RUNNING','FINISHED','FAILED') NOT NULL DEFAULT 'PENDING',
    judge_result ENUM('AC','WA','CE','RE','TLE','SE'),
    failed_case_index INT,
    time_used_ms BIGINT,
    feedback VARCHAR(500),
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_submission_user (user_id, id),
    KEY idx_submission_queue (status, id),
    FOREIGN KEY (user_id) REFERENCES app_user(id),
    FOREIGN KEY (problem_id) REFERENCES problem(id)
);
