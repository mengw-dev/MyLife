package cn.mengw21.mylife.module.timeline;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
class TimelineReadMapper {
    private final JdbcClient jdbc;

    TimelineReadMapper(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    enum Bucket {
        YEAR, MONTH, DAY;

        String expression(String column) {
            return switch (this) {
                case YEAR -> "YEAR(" + column + ")";
                case MONTH -> "MONTH(" + column + ")";
                case DAY -> "DAYOFMONTH(" + column + ")";
            };
        }
    }

    TimelineData.Bounds bounds(EntryType type, long userId, LocalDate today) {
        String sql = "SELECT MIN(" + type.dateColumn + "), MAX(" + type.dateColumn
            + "), MAX(CASE WHEN " + type.dateColumn + " <= :today THEN " + type.dateColumn + " END)"
            + " FROM " + type.table + " WHERE user_id = :userId";
        return jdbc.sql(sql).param("today", today).param("userId", userId)
            .query((rs, i) -> new TimelineData.Bounds(rs.getObject(1, LocalDate.class),
                rs.getObject(2, LocalDate.class), rs.getObject(3, LocalDate.class))).single();
    }

    TimelineData.Bounds profileBounds(long userId) {
        return jdbc.sql("SELECT MIN(year), MAX(year) FROM year_profile WHERE user_id = :userId")
            .param("userId", userId).query((rs, i) -> {
                Integer first = rs.getObject(1, Integer.class), last = rs.getObject(2, Integer.class);
                return new TimelineData.Bounds(first == null ? null : LocalDate.of(first, 1, 1),
                    last == null ? null : LocalDate.of(last, 1, 1), null);
            }).single();
    }

    Map<Integer, Long> group(EntryType type, Bucket bucket, long userId, LocalDate start, LocalDate end) {
        String expression = bucket.expression(type.dateColumn);
        String sql = "SELECT " + expression + ", COUNT(*) FROM " + type.table
            + " WHERE user_id = :userId AND " + type.dateColumn + " BETWEEN :start AND :end GROUP BY 1";
        Map<Integer, Long> counts = new HashMap<>();
        scoped(sql, userId, start, end)
            .query(rs -> { counts.put(rs.getInt(1), rs.getLong(2)); });
        return counts;
    }

    List<TimelineData.Entry> entries(EntryType type, long userId, LocalDate start, LocalDate end,
                                     long offset, int limit, boolean byDate) {
        String cover = type.mediaTable == null ? "NULL" : """
            (SELECT m.media_id FROM %s m JOIN media_file f ON f.id = m.media_id AND f.user_id = :userId
             WHERE m.%s = r.id ORDER BY m.id LIMIT 1)
            """.formatted(type.mediaTable, type.relationColumn);
        String order = byDate ? "r." + type.dateColumn + ", r.id" : "r.created_at, r.id";
        String sql = """
            SELECT r.id, r.%s AS record_date, r.title, LEFT(r.%s, 160) AS snippet,
                   r.stage_id, %s AS cover_media_id, r.created_at, r.updated_at
            FROM %s r WHERE r.user_id = :userId AND r.%s BETWEEN :start AND :end
            ORDER BY %s LIMIT :limit OFFSET :offset
            """.formatted(type.dateColumn, type.textColumn, cover, type.table, type.dateColumn, order);

        List<TimelineData.Entry> rows = scoped(sql, userId, start, end)
            .param("limit", limit).param("offset", offset)
            .query((rs, index) -> new TimelineData.Entry(
                type.code, rs.getString("id"), rs.getObject("record_date", LocalDate.class),
                rs.getString("title"), tidy(rs.getString("snippet")), rs.getString("stage_id"),
                List.of(), rs.getString("cover_media_id"), rs.getObject("created_at", LocalDateTime.class),
                rs.getObject("updated_at", LocalDateTime.class)))
            .list();
        if (rows.isEmpty()) {
            return rows;
        }
        Map<String, List<String>> tags = tags(type, userId, rows);
        return rows.stream().map(row -> new TimelineData.Entry(
            row.type(), row.id(), row.date(), row.title(), row.snippet(), row.stageId(),
            tags.getOrDefault(row.id(), List.of()), row.coverMediaId(), row.createdAt(), row.updatedAt())).toList();
    }

    List<TimelineData.Entry> previews(EntryType type, Bucket bucket, long userId, LocalDate start, LocalDate end) {
        String cover = type.mediaTable == null ? "NULL" : "(SELECT m.media_id FROM " + type.mediaTable
            + " m JOIN media_file f ON f.id=m.media_id AND f.user_id=:userId WHERE m."
            + type.relationColumn + "=r.id ORDER BY m.id LIMIT 1)";
        // Rank identifiers first; read text/media only for one candidate per bucket and type.
        String sql = "WITH ranked AS (SELECT id, ROW_NUMBER() OVER (PARTITION BY "
            + bucket.expression(type.dateColumn) + " ORDER BY " + type.dateColumn + ",created_at,id) AS rn FROM "
            + type.table + " WHERE user_id=:userId AND " + type.dateColumn + " BETWEEN :start AND :end) "
            + "SELECT r.id,r." + type.dateColumn + " AS record_date,r.title,LEFT(r." + type.textColumn
            + ",160) AS snippet,r.stage_id," + cover + " AS cover_media_id,r.created_at,r.updated_at FROM "
            + type.table + " r JOIN ranked k ON k.id=r.id AND k.rn=1 WHERE r.user_id=:userId";
        var rows = scoped(sql,userId,start,end).query((rs,i) -> new TimelineData.Entry(type.code,
            rs.getString("id"),rs.getObject("record_date",LocalDate.class),rs.getString("title"),
            tidy(rs.getString("snippet")),rs.getString("stage_id"),List.of(),rs.getString("cover_media_id"),
            rs.getObject("created_at",LocalDateTime.class),rs.getObject("updated_at",LocalDateTime.class))).list();
        if (rows.isEmpty()) return rows;
        var tags = tags(type,userId,rows);
        return rows.stream().map(r -> new TimelineData.Entry(r.type(),r.id(),r.date(),r.title(),r.snippet(),
            r.stageId(),tags.getOrDefault(r.id(),List.of()),r.coverMediaId(),r.createdAt(),r.updatedAt())).toList();
    }

    private Map<String, List<String>> tags(EntryType type, long userId, List<TimelineData.Entry> rows) {
        String sql = """
            SELECT links.%s, tag.name FROM %s links
            JOIN tag ON tag.id = links.tag_id AND tag.user_id = :userId
            WHERE links.%s IN (:ids) ORDER BY tag.name, tag.id
            """.formatted(type.relationColumn, type.tagTable, type.relationColumn);
        Map<String, List<String>> result = new HashMap<>();
        jdbc.sql(sql).param("userId", userId)
            .param("ids", rows.stream().map(row -> Long.valueOf(row.id())).toList())
            .query(rs -> { result.computeIfAbsent(rs.getString(1), id -> new ArrayList<>()).add(rs.getString(2)); });
        return result;
    }

    private JdbcClient.StatementSpec scoped(String sql, long userId, LocalDate start, LocalDate end) {
        return jdbc.sql(sql).param("userId", userId).param("start", start).param("end", end);
    }

    private static String tidy(String snippet) {
        // Snippets are rendered as text. Omit angle brackets and collapse whitespace.
        return snippet == null ? "" : snippet.replace('<', '‹').replace('>', '›').replaceAll("\\s+", " ").strip();
    }
}
