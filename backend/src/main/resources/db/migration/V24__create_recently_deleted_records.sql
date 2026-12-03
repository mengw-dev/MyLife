CREATE TABLE deleted_record (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    record_type VARCHAR(8) NOT NULL,
    record_id BIGINT NOT NULL,
    title VARCHAR(200),
    body LONGTEXT,
    understanding LONGTEXT,
    questions LONGTEXT,
    record_date DATE,
    stage_id BIGINT,
    category_id BIGINT,
    related_id BIGINT,
    note_title_snapshot VARCHAR(200),
    version BIGINT NOT NULL,
    original_created_at DATETIME(3) NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin,
    deleted_at DATETIME(3) NOT NULL,
    expires_at DATETIME(3) NOT NULL,
    UNIQUE KEY uk_deleted_record (user_id, record_type, record_id),
    KEY idx_deleted_user_date (user_id, deleted_at, id),
    KEY idx_deleted_expiry (expires_at),
    FOREIGN KEY (user_id) REFERENCES t_user(id) ON DELETE CASCADE
);

CREATE TABLE deleted_record_link (
    deleted_id BIGINT NOT NULL,
    link_type VARCHAR(12) NOT NULL,
    target_id BIGINT NOT NULL,
    original_order BIGINT NOT NULL,
    target_version BIGINT,
    PRIMARY KEY (deleted_id, link_type, target_id),
    FOREIGN KEY (deleted_id) REFERENCES deleted_record(id) ON DELETE CASCADE
);
