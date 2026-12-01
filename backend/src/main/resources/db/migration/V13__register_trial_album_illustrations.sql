ALTER TABLE media_file
    MODIFY storage_key VARCHAR(255) DEFAULT NULL COMMENT '上传文件在私有目录的存储标识',
    ADD COLUMN template_illustration_date DATE DEFAULT NULL COMMENT '内置插图在发布清单中的日期',
    ADD UNIQUE KEY uk_media_template_illustration (user_id, template_illustration_date),
    ADD CONSTRAINT chk_media_file_source CHECK (
        (storage_key IS NOT NULL AND template_illustration_date IS NULL)
        OR (storage_key IS NULL AND template_illustration_date IS NOT NULL)
    );

CREATE TABLE trial_media_override (
    trial_user_id BIGINT NOT NULL COMMENT '体验账号 ID',
    template_media_id BIGINT NOT NULL COMMENT '模板照片 ID',
    description VARCHAR(500) DEFAULT NULL COMMENT '体验账号的照片描述，NULL 表示清空',
    hidden BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否从本次体验的相册隐藏',
    PRIMARY KEY (trial_user_id, template_media_id),
    CONSTRAINT fk_trial_media_override_user
        FOREIGN KEY (trial_user_id) REFERENCES t_user (id) ON DELETE CASCADE,
    CONSTRAINT fk_trial_media_override_media
        FOREIGN KEY (template_media_id) REFERENCES media_file (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
    COMMENT = '体验账号对模板相册照片的个人修改';
