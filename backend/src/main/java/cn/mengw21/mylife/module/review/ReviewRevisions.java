package cn.mengw21.mylife.module.review;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ReviewRevisions {

    public static final int ANNUAL = 0;
    private final JdbcTemplate jdbc;

    public long get(long userId, int year, int month) {
        return jdbc.query("""
            SELECT revision FROM review_revision WHERE user_id = ? AND year = ? AND month = ?
            """, (row, index) -> row.getLong("revision"), userId, year, month).stream().findFirst().orElse(0L);
    }

    public Map<Integer, Long> listAnnual(long userId) {
        return jdbc.query("""
            SELECT year, revision FROM review_revision WHERE user_id = ? AND month = 0
            """, rows -> {
                Map<Integer, Long> result = new HashMap<>();
                while (rows.next()) result.put(rows.getInt("year"), rows.getLong("revision"));
                return result;
            }, userId);
    }

    /** 调用方在同一写入事务中持有账号行锁。删除后保留版本，避免旧页面覆盖重建后的回顾。 */
    public long advance(long userId, int year, int month, Long expected) {
        long current = get(userId, year, month);
        if (expected != null && expected != current) {
            throw new BusinessException(ApiResponse.REVIEW_VERSION_CONFLICT, "回顾已在另一处修改，请先核对最新内容");
        }
        long next = current + 1;
        jdbc.update("""
            INSERT INTO review_revision (user_id, year, month, revision)
            VALUES (?, ?, ?, ?) AS incoming
            ON DUPLICATE KEY UPDATE revision = incoming.revision
            """, userId, year, month, next);
        return next;
    }
}
