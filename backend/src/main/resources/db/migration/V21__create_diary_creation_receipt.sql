CREATE TABLE diary_creation_receipt (
    user_id BIGINT NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    diary_id BIGINT NULL,
    PRIMARY KEY (user_id, request_key),
    CONSTRAINT fk_diary_creation_user FOREIGN KEY (user_id) REFERENCES t_user(id) ON DELETE CASCADE,
    CONSTRAINT fk_diary_creation_diary FOREIGN KEY (diary_id) REFERENCES diary(id) ON DELETE SET NULL
);
