CREATE TABLE year_profile_highlight (
    year_profile_id BIGINT     NOT NULL,
    position_no     INT        NOT NULL,
    record_type     VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    record_id       BIGINT     NOT NULL,
    PRIMARY KEY (year_profile_id, position_no),
    UNIQUE KEY uk_annual_highlight_reference (year_profile_id, record_type, record_id),
    CONSTRAINT fk_annual_highlight_profile FOREIGN KEY (year_profile_id) REFERENCES year_profile (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
