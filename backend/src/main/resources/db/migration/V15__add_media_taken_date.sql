ALTER TABLE media_file
    ADD COLUMN taken_date DATE DEFAULT NULL COMMENT '用户填写的拍摄日期，未知时为空';

ALTER TABLE trial_media_override
    ADD COLUMN taken_date DATE DEFAULT NULL COMMENT '本次体验填写的拍摄日期',
    ADD COLUMN taken_date_overridden BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否覆盖拍摄日期，支持明确清空';
