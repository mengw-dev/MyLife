-- 只保存体验日记副本继承的资源日期，原稿、普通日记及已移除的插图均为空。
ALTER TABLE diary
    ADD COLUMN trial_illustration_date DATE NULL COMMENT '体验副本沿用的内置插图日期';
