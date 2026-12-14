ALTER TABLE t_user
    ADD COLUMN session_version BIGINT NOT NULL DEFAULT 0 COMMENT '改密与找回成功后递增，使旧会话失效';
