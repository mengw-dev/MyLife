CREATE INDEX idx_diary_user_date_created
    ON diary (user_id, record_date, created_at, id);

CREATE INDEX idx_study_user_date_created
    ON study_record (user_id, study_date, created_at, id);

CREATE INDEX idx_event_user_date_created
    ON important_event (user_id, event_date, created_at, id);
