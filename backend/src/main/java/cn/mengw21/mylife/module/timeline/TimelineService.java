package cn.mengw21.mylife.module.timeline;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.timeline.TimelineReadMapper.BucketCount;
import cn.mengw21.mylife.module.yearprofile.service.YearProfileService;
import cn.mengw21.mylife.module.yearprofile.vo.YearProfileVO;
import cn.mengw21.mylife.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static cn.mengw21.mylife.module.timeline.TimelineData.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TimelineService {
    private final TimelineReadMapper mapper;
    private final YearProfileService profiles;

    public PageResponse<LibraryItem> listLibraryRecords(String types, String q, int page, int size) {
        var codes = EntryType.parse(types).stream().map(type -> type.code).collect(Collectors.toSet());
        return loadRecordPage(codes, CurrentUser.requireUserId(), q, page, size);
    }

    public PageResponse<LibraryItem> searchRecords(String types, String q, int page, int size) {
        Set<String> supported = Set.of("diary", "note", "study", "event");
        Set<String> selected = types == null ? supported : new HashSet<>(List.of(types.split(",", -1)));
        if (!supported.containsAll(selected) || q.isBlank()) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请输入关键词并选择有效的记录类型");
        }
        return loadRecordPage(selected, CurrentUser.requireUserId(), q, page, size);
    }

    private PageResponse<LibraryItem> loadRecordPage(Set<String> types, long userId, String keyword, int page, int size) {
        long total = mapper.countRecords(types, userId, keyword);
        long offset = ((long) page - 1) * size;
        List<LibraryItem> records = offset < total
            ? mapper.selectRecords(types, userId, keyword, offset, size)
            : List.of();
        return new PageResponse<>(records, page, size, total, Math.ceilDiv(total, size));
    }

    public Bounds getNavigationBounds(String types) {
        long userId = CurrentUser.requireUserId();
        var values = new ArrayList<Bounds>();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        for (EntryType type : EntryType.parse(types)) {
            values.add(mapper.selectRecordDateBounds(type.code, userId, today));
        }
        values.add(mapper.selectYearProfileDateBounds(userId));
        values.removeIf(Objects::isNull);
        return new Bounds(
            values.stream().map(Bounds::firstDate).filter(Objects::nonNull).min(LocalDate::compareTo).orElse(null),
            values.stream().map(Bounds::lastDate).filter(Objects::nonNull).max(LocalDate::compareTo).orElse(null),
            values.stream().map(Bounds::recentDate).filter(Objects::nonNull).max(LocalDate::compareTo).orElse(null));
    }

    public List<YearSummary> listYearSummaries(Integer from, Integer to, String types) {
        if ((from == null) != (to == null) || (from != null &&
            (from < 1000 || to > 9999 || from > to || (long) to - from >= 200))) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请提供有效的起止年份，最多查询 200 年");
        }
        int start = from == null ? 1000 : from;
        int end = to == null ? 9999 : to;
        long userId = CurrentUser.requireUserId();
        Set<EntryType> selectedTypes = EntryType.parse(types);
        LocalDate startDate = LocalDate.of(start, 1, 1);
        LocalDate endDate = LocalDate.of(end, 12, 31);
        var grouped = loadCountsByType(selectedTypes, TimelineReadMapper.Bucket.YEAR, userId, startDate, endDate);
        var profileMap = profiles.list(start, end).stream()
            .collect(Collectors.toMap(YearProfileVO::year, Function.identity()));
        var years = new TreeSet<>(profileMap.keySet());
        var previews = selectPeriodPreviews(selectedTypes, TimelineReadMapper.Bucket.YEAR, userId, startDate, endDate);
        grouped.values().forEach(buckets -> years.addAll(buckets.keySet()));
        return years.stream().map(year -> {
            var counts = readBucketCounts(grouped, year);
            var profile = profileMap.get(year);
            return new YearSummary(year, profileTitle(profile), profileSummary(profile), profileCoverMediaId(profile),
                counts.diaryCount(), counts.studyCount(), counts.eventCount(), counts.hasRecords(), previews.get(year));
        }).toList();
    }

    public YearDetail getYearDetail(int year, String types, long page, int size) {
        long userId = CurrentUser.requireUserId();
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);
        Set<EntryType> selectedTypes = EntryType.parse(types);
        var grouped = loadCountsByType(selectedTypes, TimelineReadMapper.Bucket.MONTH, userId, start, end);
        var previews = selectPeriodPreviews(selectedTypes, TimelineReadMapper.Bucket.MONTH, userId, start, end);
        var months = IntStream.rangeClosed(1, 12).mapToObj(month -> {
            var count = readBucketCounts(grouped, month);
            return new MonthStat(month, count.diaryCount(), count.studyCount(), count.eventCount(), count.hasRecords(), previews.get(month));
        }).toList();
        long total = months.stream().mapToLong(MonthStat::eventCount).sum();
        var pagination = buildPagination(page, size, total);
        var events = loadEntryPage(EntryType.EVENT, userId, start, end, pagination, true);
        var profile = profiles.list(year, year).stream().findFirst().orElse(null);
        return new YearDetail(year, profileTitle(profile), profileSummary(profile), profileCoverMediaId(profile), months, events, pagination);
    }

    public List<DayStat> listMonthDayStats(int year, int month, String types) {
        YearMonth yearMonth = YearMonth.of(year, month);
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();
        Set<EntryType> selectedTypes = EntryType.parse(types);
        long userId = CurrentUser.requireUserId();
        var grouped = loadCountsByType(selectedTypes, TimelineReadMapper.Bucket.DAY, userId, start, end);
        var previews = selectPeriodPreviews(selectedTypes, TimelineReadMapper.Bucket.DAY, userId, start, end);
        return IntStream.rangeClosed(1, yearMonth.lengthOfMonth()).mapToObj(day -> {
            var count = readBucketCounts(grouped, day);
            return new DayStat(yearMonth.atDay(day), count.diaryCount(), count.studyCount(), count.eventCount(),
                count.hasRecords(), previews.get(day));
        }).filter(DayStat::hasRecords).toList();
    }

    public DayDetail getDayDetail(LocalDate date, String types, long diaryPage, long studyPage, long eventPage, int size) {
        long userId = CurrentUser.requireUserId();
        var count = readBucketCounts(loadCountsByType(EntryType.parse(types), TimelineReadMapper.Bucket.DAY, userId, date, date),
            date.getDayOfMonth());
        var diary = buildPagination(diaryPage, size, count.diaryCount());
        var study = buildPagination(studyPage, size, count.studyCount());
        var event = buildPagination(eventPage, size, count.eventCount());
        return new DayDetail(date, loadEntryPage(EntryType.DIARY, userId, date, date, diary, false),
            loadEntryPage(EntryType.STUDY, userId, date, date, study, false),
            loadEntryPage(EntryType.EVENT, userId, date, date, event, false),
            count, new DayPagination(diary, study, event));
    }

    private Map<EntryType, Map<Integer, Long>> loadCountsByType(Set<EntryType> selected, TimelineReadMapper.Bucket bucket,
                                                      long userId, LocalDate start, LocalDate end) {
        Map<EntryType, Map<Integer, Long>> result = new EnumMap<>(EntryType.class);
        for (EntryType type : selected) {
            var counts = mapper.countRecordsByBucket(type.code, bucket, userId, start, end).stream()
                .collect(Collectors.toMap(BucketCount::bucket, BucketCount::count));
            result.put(type, counts);
        }
        return result;
    }

    private Counts readBucketCounts(Map<EntryType, Map<Integer, Long>> grouped, int bucket) {
        return new Counts(readTypeCount(grouped, EntryType.DIARY, bucket), readTypeCount(grouped, EntryType.STUDY, bucket),
            readTypeCount(grouped, EntryType.EVENT, bucket));
    }

    private long readTypeCount(Map<EntryType, Map<Integer, Long>> grouped, EntryType type, int bucket) {
        return grouped.getOrDefault(type, Map.of()).getOrDefault(bucket, 0L);
    }

    private List<Entry> loadEntryPage(EntryType type, long userId, LocalDate start, LocalDate end,
                                Pagination pagination, boolean byDate) {
        if (pagination.page() > pagination.pages()) {
            return List.of();
        }
        return mapper.selectEntryPage(type.code, userId, start, end, (pagination.page() - 1) * pagination.pageSize(),
            pagination.pageSize(), byDate);
    }

    private Map<Integer, Entry> selectPeriodPreviews(Set<EntryType> selectedTypes, TimelineReadMapper.Bucket bucket,
                                                     long userId, LocalDate start, LocalDate end) {
        Map<Integer, Entry> result = new HashMap<>();
        var order = java.util.Comparator.comparing((Entry e) -> !e.type().equals("event"))
            .thenComparing(Entry::date)
            .thenComparingInt(e -> switch(e.type()) { case "diary" -> 0; case "study" -> 1; default -> 2; })
            .thenComparing(Entry::createdAt).thenComparing(e -> new java.math.BigInteger(e.id()));
        for (EntryType type : selectedTypes) {
            for (var entry : mapper.selectPreviewCandidates(type.code, bucket, userId, start, end)) {
                int key = switch (bucket) {
                    case YEAR -> entry.date().getYear();
                    case MONTH -> entry.date().getMonthValue();
                    case DAY -> entry.date().getDayOfMonth();
                };
                result.merge(key, entry, (current, candidate) -> order.compare(current, candidate) <= 0 ? current : candidate);
            }
        }
        return result;
    }

    private static Pagination buildPagination(long page, int size, long total) {
        return new Pagination(page, size, total, Math.ceilDiv(total, size));
    }

    private static String profileTitle(YearProfileVO profile) {
        return profile == null ? null : profile.title();
    }

    private static String profileSummary(YearProfileVO profile) {
        return profile == null ? null : profile.summary();
    }

    private static String profileCoverMediaId(YearProfileVO profile) {
        return profile == null || profile.coverMediaId() == null ? null : profile.coverMediaId().toString();
    }
}
