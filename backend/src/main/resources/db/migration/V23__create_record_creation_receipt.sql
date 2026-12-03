CREATE TABLE record_creation_receipt (
    user_id BIGINT NOT NULL,
    record_type ENUM('STUDY', 'EVENT') NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    study_id BIGINT NULL,
    event_id BIGINT NULL,
    PRIMARY KEY (user_id, record_type, request_key),
    FOREIGN KEY (user_id) REFERENCES t_user(id) ON DELETE CASCADE,
    FOREIGN KEY (study_id) REFERENCES study_record(id) ON DELETE SET NULL,
    FOREIGN KEY (event_id) REFERENCES important_event(id) ON DELETE SET NULL
);
