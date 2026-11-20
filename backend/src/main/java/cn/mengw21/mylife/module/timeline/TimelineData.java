package cn.mengw21.mylife.module.timeline;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class TimelineData {
    public record LibraryItem(String type, String id, LocalDate date, String title, String snippet) {
        public LibraryItem {
            snippet = normalizeSnippet(snippet);
        }
    }

    private TimelineData() {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Bounds(LocalDate firstDate, LocalDate lastDate, LocalDate recentDate) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record YearSummary(int year, String title, String summary, String coverMediaId,
                              long diaryCount, long studyCount, long eventCount, boolean hasRecords, Entry preview) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record YearDetail(int year, String title, String summary, String coverMediaId,
                             List<MonthStat> months, List<Entry> events, Pagination eventPagination) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record MonthStat(int month, long diaryCount, long studyCount, long eventCount, boolean hasRecords, Entry preview) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record DayStat(LocalDate date, long diaryCount, long studyCount, long eventCount, boolean hasRecords, Entry preview) {}

    public record DayDetail(LocalDate date, List<Entry> diaries, List<Entry> studyRecords, List<Entry> events,
                            Counts counts, DayPagination pagination) {}

    public record Counts(long diaryCount, long studyCount, long eventCount) {
        boolean hasRecords() {
            return diaryCount + studyCount + eventCount > 0;
        }
    }

    public record DayPagination(Pagination diary, Pagination study, Pagination event) {}

    public record Pagination(long page, int pageSize, long total, long pages) {}

    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Entry(String type, String id, LocalDate date, String title, String snippet, String stageId,
                        String coverMediaId, LocalDateTime createdAt, LocalDateTime updatedAt) {
        public Entry {
            snippet = normalizeSnippet(snippet);
        }
    }

    private static String normalizeSnippet(String snippet) {
        return snippet == null ? "" : snippet.replace('<', '‹').replace('>', '›').replaceAll("\\s+", " ").strip();
    }
}
