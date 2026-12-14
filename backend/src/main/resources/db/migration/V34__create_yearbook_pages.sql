CREATE TABLE yearbook_cover (
    user_id BIGINT NOT NULL PRIMARY KEY,
    title VARCHAR(24) NOT NULL,
    dedication VARCHAR(500) NOT NULL,
    version BIGINT NOT NULL,
    FOREIGN KEY (user_id) REFERENCES t_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 使用对用户可见的 ID，体验账号复制模板记录后仍指向同一页。
CREATE TABLE yearbook_bookmark (
    user_id BIGINT NOT NULL,
    record_type VARCHAR(5) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    record_id BIGINT NOT NULL,
    deleted_id BIGINT NULL,
    PRIMARY KEY (user_id, record_type, record_id),
    CHECK (record_type IN ('diary', 'study', 'event')),
    FOREIGN KEY (user_id) REFERENCES t_user(id) ON DELETE CASCADE,
    FOREIGN KEY (deleted_id) REFERENCES deleted_record(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE diary_afterthought (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    diary_id BIGINT NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    written_on DATE NOT NULL,
    content VARCHAR(2000) NOT NULL,
    deleted_id BIGINT NULL,
    UNIQUE KEY uk_afterthought_key (user_id, request_key),
    KEY idx_afterthought_diary (user_id, diary_id, id),
    FOREIGN KEY (user_id) REFERENCES t_user(id) ON DELETE CASCADE,
    FOREIGN KEY (deleted_id) REFERENCES deleted_record(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
