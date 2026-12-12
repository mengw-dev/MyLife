-- 手动记录的天气随日记归档，恢复时原样带回。旧记录均留空。
ALTER TABLE diary ADD COLUMN weather_code VARCHAR(32) NULL COMMENT '手动记录的天气';
ALTER TABLE deleted_record ADD COLUMN weather_code VARCHAR(32) NULL COMMENT '日记归档时的天气';
