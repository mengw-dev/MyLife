CREATE TABLE review_revision (
    user_id   BIGINT      NOT NULL,
    year      SMALLINT    NOT NULL,
    month     TINYINT     NOT NULL,
    revision  BIGINT      NOT NULL,
    PRIMARY KEY (user_id, year, month),
    CONSTRAINT fk_review_revision_user FOREIGN KEY (user_id) REFERENCES t_user (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
