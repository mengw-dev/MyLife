-- 同一条日记或事件可在多个年份入选。先保留各自位置，随存档最终清理。
ALTER TABLE year_profile_highlight
    ADD COLUMN deleted_id BIGINT NULL,
    ADD KEY idx_annual_highlight_source (record_type, record_id),
    ADD CONSTRAINT fk_annual_highlight_deleted
        FOREIGN KEY (deleted_id) REFERENCES deleted_record (id) ON DELETE CASCADE;

-- 升级前已进入回收站的项目同样要在编辑年度时保留；只绑定同账号同类型的存档。
UPDATE year_profile_highlight AS item
JOIN year_profile AS profile ON profile.id = item.year_profile_id
JOIN deleted_record AS archive
    ON archive.user_id = profile.user_id
    AND archive.record_id = item.record_id
    AND archive.record_type = CASE item.record_type WHEN 'diary' THEN 'DIARY' WHEN 'event' THEN 'EVENT' END
SET item.deleted_id = archive.id;
