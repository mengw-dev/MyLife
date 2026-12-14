package cn.mengw21.mylife.module.yearprofile.highlight;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Component
@RequiredArgsConstructor
public class YearHighlights {
    public static final int MAX_ITEMS = 20;

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    public Map<Integer, List<YearHighlightVO>> findVisible(long userId, int fromYear, int toYear) {
        return jdbc.query("""
            SELECT profile.year, item.record_type, item.record_id,
                   COALESCE(picked_diary.title, picked_event.title,
                            NULLIF(picked_photo.description, ''), picked_photo.original_name) AS title,
                   COALESCE(picked_diary.record_date, picked_event.event_date, picked_photo.taken_date) AS record_date
            FROM year_profile AS profile
            JOIN year_profile_highlight AS item ON item.year_profile_id = profile.id
            LEFT JOIN diary AS picked_diary
                ON item.record_type = 'diary' AND picked_diary.id = item.record_id
                AND picked_diary.user_id = profile.user_id
            LEFT JOIN important_event AS picked_event
                ON item.record_type = 'event' AND picked_event.id = item.record_id
                AND picked_event.user_id = profile.user_id
            LEFT JOIN media_file AS picked_photo
                ON item.record_type = 'photo' AND picked_photo.id = item.record_id
                AND picked_photo.user_id = profile.user_id
            WHERE profile.user_id = ? AND profile.year BETWEEN ? AND ?
                AND item.deleted_id IS NULL
                AND COALESCE(picked_diary.id, picked_event.id, picked_photo.id) IS NOT NULL
            ORDER BY profile.year, item.position_no
            """, rows -> {
                Map<Integer, List<YearHighlightVO>> byYear = new java.util.HashMap<>();
                while (rows.next()) {
                    byYear.computeIfAbsent(rows.getInt("year"), year -> new ArrayList<>()).add(new YearHighlightVO(
                        rows.getString("record_type"), rows.getLong("record_id"), rows.getString("title"),
                        rows.getObject("record_date", LocalDate.class)
                    ));
                }
                return byYear;
            }, userId, fromYear, toYear);
    }

    public void verifyOwnedRecords(long userId, List<YearHighlightSaveRequest> items) {
        if (items.stream().anyMatch(Objects::isNull) || items.stream().distinct().count() != items.size()) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "年度精选不能包含空项或重复记录");
        }
        var idsByType = items.stream().collect(Collectors.groupingBy(YearHighlightSaveRequest::type,
            Collectors.mapping(YearHighlightSaveRequest::id, Collectors.toList())));
        verifyOwned(userId, idsByType.get("diary"), """
            SELECT COUNT(*) FROM diary WHERE user_id = :userId AND id IN (:ids)
            """);
        verifyOwned(userId, idsByType.get("event"), """
            SELECT COUNT(*) FROM important_event WHERE user_id = :userId AND id IN (:ids)
            """);
    }

    private void verifyOwned(long userId, List<Long> ids, String query) {
        if (ids == null) return;
        Long found = namedJdbc.queryForObject(query, Map.of("userId", userId, "ids", ids), Long.class);
        if (found == null || found != ids.size()) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "年度精选中的记录不存在");
        }
    }

    /** 调用方持有账号锁。绑定存档时隐藏，恢复时解除绑定；两者都改变编辑器看到的精选。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void setRecordArchive(long userId, String type, long recordId, Long archiveId) {
        int affected = jdbc.update("""
            UPDATE year_profile_highlight AS item
            JOIN year_profile AS profile ON profile.id = item.year_profile_id
            SET item.deleted_id = ?
            WHERE profile.user_id = ? AND item.record_type = ? AND item.record_id = ?
            """, archiveId, userId, type, recordId);
        if (affected > 0) {
            advanceAffectedYears(userId, type, recordId);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void removePhoto(long userId, long mediaId) {
        removePermanently(userId, "photo", mediaId);
    }

    /** 照片和体验账号自建记录不经过回收站。先更新受影响的年份，再解除引用。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void removePermanently(long userId, String type, long recordId) {
        if (advanceAffectedYears(userId, type, recordId) == 0) return;
        jdbc.update("""
            DELETE item FROM year_profile_highlight AS item
            JOIN year_profile AS profile ON profile.id = item.year_profile_id
            WHERE profile.user_id = ? AND item.record_type = ? AND item.record_id = ?
            """, userId, type, recordId);
    }

    private int advanceAffectedYears(long userId, String type, long recordId) {
        return jdbc.update("""
            INSERT INTO review_revision (user_id, year, month, revision)
            SELECT profile.user_id, profile.year, 0, 1
            FROM year_profile_highlight AS item
            JOIN year_profile AS profile ON profile.id = item.year_profile_id
            WHERE profile.user_id = ? AND item.record_type = ? AND item.record_id = ?
            ON DUPLICATE KEY UPDATE revision = review_revision.revision + 1
            """, userId, type, recordId);
    }

    /** 仅替换编辑器可见的项目。隐藏项目保留原槽位，避免保存标题时丢失其恢复关系。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void replace(long profileId, List<YearHighlightSaveRequest> items) {
        var reserved = jdbc.queryForList("""
            SELECT position_no FROM year_profile_highlight
            WHERE year_profile_id = ? AND deleted_id IS NOT NULL FOR UPDATE
            """, Integer.class, profileId);
        var positions = IntStream.range(0, MAX_ITEMS).filter(i -> !reserved.contains(i)).toArray();
        if (items.size() > positions.length) {
            throw new BusinessException(ApiResponse.CONFLICT,
                "回收站中的精选仍保留位置，本次最多可选 " + positions.length + " 项");
        }
        jdbc.update("""
            DELETE FROM year_profile_highlight WHERE year_profile_id = ? AND deleted_id IS NULL
            """, profileId);
        if (items.isEmpty()) return;
        var rows = IntStream.range(0, items.size()).mapToObj(index -> {
            var item = items.get(index);
            return new Object[] {profileId, positions[index], item.type(), item.id()};
        }).toList();
        jdbc.batchUpdate("""
            INSERT INTO year_profile_highlight (year_profile_id, position_no, record_type, record_id)
            VALUES (?, ?, ?, ?)
            """, rows);
    }
}
