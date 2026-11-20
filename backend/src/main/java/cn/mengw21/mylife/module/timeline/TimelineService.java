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
import java.util.EnumMap;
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

    public PageResponse<LibraryItem> records(String types, String q, int page, int size) {
        var codes = EntryType.parse(types).stream().map(type -> type.code).collect(Collectors.toSet());
        return recordPage(codes, userId(), q, page, size);
    }

    public PageResponse<LibraryItem> search(String types, String q, int page, int size) {
        Set<String> supported = Set.of("diary", "note", "study", "event");
        Set<String> selected = types == null ? supported : new java.util.HashSet<>(List.of(types.split(",", -1)));
        if (!supported.containsAll(selected) || q.isBlank()) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请输入关键词并选择有效的记录类型");
        }
        return recordPage(selected, userId(), q, page, size);
    }

    private PageResponse<LibraryItem> recordPage(Set<String> types, long userId, String keyword, int page, int size) {
        long total = mapper.countRecords(types, userId, keyword);
        long offset = ((long) page - 1) * size;
        List<LibraryItem> records = offset < total
            ? mapper.selectRecords(types, userId, keyword, offset, size)
            : List.of();
        return new PageResponse<>(records, page, size, total, Math.ceilDiv(total, size));
    }

    public Bounds bounds(String types) {
        long userId = userId();
        var values = new java.util.ArrayList<Bounds>();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        for (EntryType type : EntryType.parse(types)) values.add(mapper.bounds(type.code, userId, today));
        values.add(mapper.profileBounds(userId));
        values.removeIf(Objects::isNull);
        return new Bounds(values.stream().map(Bounds::firstDate).filter(java.util.Objects::nonNull).min(LocalDate::compareTo).orElse(null),
            values.stream().map(Bounds::lastDate).filter(java.util.Objects::nonNull).max(LocalDate::compareTo).orElse(null),
            values.stream().map(Bounds::recentDate).filter(java.util.Objects::nonNull).max(LocalDate::compareTo).orElse(null));
    }

    public List<YearSummary> years(Integer from, Integer to, String types) {
        if ((from == null) != (to == null) || (from != null &&
            (from < 1000 || to > 9999 || from > to || (long) to - from >= 200))) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请提供有效的起止年份，最多查询 200 年");
        }
        int start = from == null ? 1000 : from;
        int end = to == null ? 9999 : to;
        long userId = userId();
        var grouped = group(EntryType.parse(types), TimelineReadMapper.Bucket.YEAR, userId,
            LocalDate.of(start, 1, 1), LocalDate.of(end, 12, 31));
        var profileMap = profiles.list(start, end).stream()
            .collect(Collectors.toMap(YearProfileVO::year, Function.identity()));
        var years = new TreeSet<>(profileMap.keySet());
        var previews = previews(types, TimelineReadMapper.Bucket.YEAR, userId, LocalDate.of(start,1,1), LocalDate.of(end,12,31));
        grouped.values().forEach(buckets -> years.addAll(buckets.keySet()));
        return years.stream().map(year -> {
            var counts = counts(grouped, year);
            var profile = profileMap.get(year);
            return new YearSummary(year, title(profile), summary(profile), cover(profile),
                counts.diaryCount(), counts.studyCount(), counts.eventCount(), counts.hasRecords(), previews.get(year));
        }).toList();
    }

    public YearDetail year(int year, String types, long page, int size) {
        long userId = userId();
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);
        var grouped = group(EntryType.parse(types), TimelineReadMapper.Bucket.MONTH, userId, start, end);
        var previews = previews(types, TimelineReadMapper.Bucket.MONTH, userId, start, end);
        var months = IntStream.rangeClosed(1, 12).mapToObj(month -> {
            var count = counts(grouped, month);
            return new MonthStat(month, count.diaryCount(), count.studyCount(), count.eventCount(), count.hasRecords(), previews.get(month));
        }).toList();
        long total = months.stream().mapToLong(MonthStat::eventCount).sum();
        var pagination = pagination(page, size, total);
        var events = entries(EntryType.EVENT, userId, start, end, pagination, true);
        var profile = profiles.list(year, year).stream().findFirst().orElse(null);
        return new YearDetail(year, title(profile), summary(profile), cover(profile), months, events, pagination);
    }

    public List<DayStat> month(int year, int month, String types) {
        YearMonth ym = YearMonth.of(year, month);
        var grouped = group(EntryType.parse(types), TimelineReadMapper.Bucket.DAY, userId(), ym.atDay(1), ym.atEndOfMonth());
        var previews = previews(types, TimelineReadMapper.Bucket.DAY, userId(), ym.atDay(1), ym.atEndOfMonth());
        return IntStream.rangeClosed(1, ym.lengthOfMonth()).mapToObj(day -> {
            var count = counts(grouped, day);
            return new DayStat(ym.atDay(day), count.diaryCount(), count.studyCount(), count.eventCount(), count.hasRecords(), previews.get(day));
        }).filter(DayStat::hasRecords).toList();
    }

    public DayDetail day(LocalDate date, String types, long diaryPage, long studyPage, long eventPage, int size) {
        long userId = userId();
        var count = counts(group(EntryType.parse(types), TimelineReadMapper.Bucket.DAY, userId, date, date),
            date.getDayOfMonth());
        var diary = pagination(diaryPage, size, count.diaryCount());
        var study = pagination(studyPage, size, count.studyCount());
        var event = pagination(eventPage, size, count.eventCount());
        return new DayDetail(date, entries(EntryType.DIARY, userId, date, date, diary, false),
            entries(EntryType.STUDY, userId, date, date, study, false),
            entries(EntryType.EVENT, userId, date, date, event, false),
            count, new DayPagination(diary, study, event));
    }

    private Map<EntryType, Map<Integer, Long>> group(Set<EntryType> selected, TimelineReadMapper.Bucket bucket,
                                                      long userId, LocalDate start, LocalDate end) {
        Map<EntryType, Map<Integer, Long>> result = new EnumMap<>(EntryType.class);
        for (EntryType type : selected) {
            var counts = mapper.group(type.code, bucket, userId, start, end).stream()
                .collect(Collectors.toMap(BucketCount::bucket, BucketCount::count));
            result.put(type, counts);
        }
        return result;
    }

    private Counts counts(Map<EntryType, Map<Integer, Long>> grouped, int bucket) {
        return new Counts(count(grouped, EntryType.DIARY, bucket), count(grouped, EntryType.STUDY, bucket),
            count(grouped, EntryType.EVENT, bucket));
    }

    private long count(Map<EntryType, Map<Integer, Long>> grouped, EntryType type, int bucket) {
        return grouped.getOrDefault(type, Map.of()).getOrDefault(bucket, 0L);
    }

    private List<Entry> entries(EntryType type, long userId, LocalDate start, LocalDate end,
                                Pagination pagination, boolean byDate) {
        if (pagination.page() > pagination.pages()) {
            return List.of();
        }
        return mapper.entries(type.code, userId, start, end, (pagination.page() - 1) * pagination.pageSize(),
            pagination.pageSize(), byDate);
    }

    private Map<Integer, Entry> previews(String types, TimelineReadMapper.Bucket bucket, long userId, LocalDate start, LocalDate end) {
        Map<Integer, Entry> result = new java.util.HashMap<>();
        var order = java.util.Comparator.comparing((Entry e) -> !e.type().equals("event"))
            .thenComparing(Entry::date)
            .thenComparingInt(e -> switch(e.type()) { case "diary" -> 0; case "study" -> 1; default -> 2; })
            .thenComparing(Entry::createdAt).thenComparing(e -> new java.math.BigInteger(e.id()));
        for (var type : EntryType.parse(types)) {
            for (var entry : mapper.previews(type.code, bucket, userId, start, end)) {
                int key = switch(bucket) { case YEAR -> entry.date().getYear(); case MONTH -> entry.date().getMonthValue(); case DAY -> entry.date().getDayOfMonth(); };
                result.merge(key,entry,(a,b) -> order.compare(a,b) <= 0 ? a : b);
            }
        }
        return result;
    }

    private static Pagination pagination(long page, int size, long total) {
        return new Pagination(page, size, total, Math.ceilDiv(total, size));
    }

    private static String title(YearProfileVO profile) {
        return profile == null ? null : profile.title();
    }

    private static String summary(YearProfileVO profile) {
        return profile == null ? null : profile.summary();
    }

    private static String cover(YearProfileVO profile) {
        return profile == null || profile.coverMediaId() == null ? null : profile.coverMediaId().toString();
    }

    private static long userId() {
        Long userId = CurrentUser.getUserId();
        if (userId == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "请先登录");
        }
        return userId;
    }
}
