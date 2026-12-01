ALTER TABLE month_profile
    ADD COLUMN summary TEXT NULL COMMENT '用户填写的月度回顾正文',
    ADD COLUMN cover_media_id BIGINT NULL COMMENT '用户选定的相册封面',
    ADD CONSTRAINT fk_month_profile_cover FOREIGN KEY (cover_media_id) REFERENCES media_file (id) ON DELETE SET NULL;
