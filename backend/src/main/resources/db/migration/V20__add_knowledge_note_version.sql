ALTER TABLE knowledge_note
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '笔记编辑版本，成功修改后递增';
