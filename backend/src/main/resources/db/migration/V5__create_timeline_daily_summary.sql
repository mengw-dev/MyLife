CREATE TABLE timeline_daily_summary (
    user_id           BIGINT     NOT NULL,
    record_date       DATE       NOT NULL,
    record_type       VARCHAR(5) NOT NULL,
    record_count      BIGINT     NOT NULL,
    preview_record_id BIGINT     NOT NULL,
    PRIMARY KEY (user_id, record_type, record_date),
    CONSTRAINT fk_timeline_daily_user FOREIGN KEY (user_id) REFERENCES t_user (id) ON DELETE CASCADE,
    CONSTRAINT chk_timeline_daily_type CHECK (record_type IN ('diary', 'study', 'event')),
    CONSTRAINT chk_timeline_daily_count CHECK (record_count > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO timeline_daily_summary (user_id, record_date, record_type, record_count, preview_record_id)
WITH records AS (
    SELECT user_id, record_date, 'diary' AS record_type, id, created_at FROM diary
    UNION ALL
    SELECT user_id, study_date, 'study', id, created_at FROM study_record
    UNION ALL
    SELECT user_id, event_date, 'event', id, created_at FROM important_event
), ranked AS (
    SELECT user_id, record_date, record_type, id,
           COUNT(*) OVER (PARTITION BY user_id, record_date, record_type) AS record_count,
           ROW_NUMBER() OVER (PARTITION BY user_id, record_date, record_type ORDER BY created_at, id) AS rank_no
    FROM records
)
SELECT user_id, record_date, record_type, record_count, id
FROM ranked
WHERE rank_no = 1;
