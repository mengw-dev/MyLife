CREATE TABLE diary_cloud_draft (
    user_id      BIGINT       NOT NULL,
    draft_key    VARCHAR(64)  CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    revision     BIGINT       NOT NULL,
    payload      JSON         NULL,
    updated_at   DATETIME(3)  NOT NULL,
    PRIMARY KEY (user_id, draft_key),
    KEY idx_diary_cloud_draft_user_updated (user_id, updated_at),
    CONSTRAINT fk_diary_cloud_draft_user FOREIGN KEY (user_id) REFERENCES t_user (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
