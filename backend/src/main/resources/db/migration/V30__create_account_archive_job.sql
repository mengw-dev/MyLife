CREATE TABLE account_archive_job (
    id           CHAR(36)     CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id      BIGINT       NOT NULL,
    status       VARCHAR(12)  CHARACTER SET ascii NOT NULL,
    run_token    CHAR(36)     CHARACTER SET ascii COLLATE ascii_bin NULL,
    storage_key  VARCHAR(255) NULL,
    error_text   VARCHAR(250) NULL,
    updated_at   DATETIME(3)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_account_archive_job_owner (user_id, updated_at),
    KEY idx_account_archive_job_status (status, updated_at),
    CONSTRAINT fk_account_archive_job_user FOREIGN KEY (user_id) REFERENCES t_user (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
