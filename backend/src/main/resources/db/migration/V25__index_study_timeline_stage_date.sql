CREATE INDEX idx_study_user_stage_date_created
    ON study_record (user_id, stage_id, study_date, created_at, id);
