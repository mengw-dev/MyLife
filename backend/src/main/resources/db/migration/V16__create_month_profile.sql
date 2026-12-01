CREATE TABLE month_profile (
    user_id BIGINT NOT NULL,
    year SMALLINT NOT NULL,
    month TINYINT NOT NULL,
    title VARCHAR(120) NULL,
    PRIMARY KEY (user_id, year, month),
    CONSTRAINT fk_month_profile_user FOREIGN KEY (user_id) REFERENCES t_user (id) ON DELETE CASCADE,
    CONSTRAINT chk_month_profile_year CHECK (year BETWEEN 1000 AND 9999),
    CONSTRAINT chk_month_profile_month CHECK (month BETWEEN 1 AND 12)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
