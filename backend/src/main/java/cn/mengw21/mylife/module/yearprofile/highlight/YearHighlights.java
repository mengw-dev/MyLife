package cn.mengw21.mylife.module.yearprofile.highlight;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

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

    public void replace(long profileId, List<YearHighlightSaveRequest> items) {
        jdbc.update("DELETE FROM year_profile_highlight WHERE year_profile_id = ?", profileId);
        if (items.isEmpty()) return;
        var rows = IntStream.range(0, items.size()).mapToObj(position -> {
            var item = items.get(position);
            return new Object[] {profileId, position, item.type(), item.id()};
        }).toList();
        jdbc.batchUpdate("""
            INSERT INTO year_profile_highlight (year_profile_id, position_no, record_type, record_id)
            VALUES (?, ?, ?, ?)
            """, rows);
    }
}
