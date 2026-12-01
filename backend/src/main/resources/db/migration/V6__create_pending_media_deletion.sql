CREATE TABLE pending_media_deletion (
    storage_key VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    next_attempt_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (storage_key),
    KEY idx_pending_media_deletion_due (next_attempt_at)
) ENGINE = InnoDB;
