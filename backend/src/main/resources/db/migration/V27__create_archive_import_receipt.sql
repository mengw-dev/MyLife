CREATE TABLE archive_import_receipt (
    user_id         BIGINT      NOT NULL,
    fingerprint     CHAR(64)    NOT NULL,
    skipped_periods MEDIUMTEXT  NOT NULL,
    PRIMARY KEY (user_id, fingerprint),
    CONSTRAINT fk_archive_import_receipt_user
        FOREIGN KEY (user_id) REFERENCES t_user (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
