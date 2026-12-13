package cn.mengw21.mylife.module.timeline.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.monthprofile.service.MonthProfileService;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.mapper.TimelineReadMapper.SummaryBucket;
import cn.mengw21.mylife.module.timeline.mapper.TimelineReadMapper;
import cn.mengw21.mylife.module.timeline.service.TimelineService;
import cn.mengw21.mylife.module.timeline.vo.TimelineBoundsVO;
import cn.mengw21.mylife.module.timeline.vo.TimelineLibraryItemVO;
import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayDetailVO;
import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayOverviewVO;
import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayPaginationVO;
import cn.mengw21.mylife.module.timeline.vo.month.TimelineMonthDetailVO;
import cn.mengw21.mylife.module.timeline.vo.month.TimelineMonthOverviewVO;
import cn.mengw21.mylife.module.timeline.vo.shared.TimelineCountsVO;
import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;
import cn.mengw21.mylife.module.timeline.vo.shared.TimelinePaginationVO;
import cn.mengw21.mylife.module.timeline.vo.year.TimelineYearDetailVO;
import cn.mengw21.mylife.module.timeline.vo.year.TimelineYearOverviewVO;
import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations;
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

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TimelineServiceImpl implements TimelineService {
    private final TimelineReadMapper mapper;
    private final YearProfileService profiles;
    private final MonthProfileService monthProfiles;
    private final CollegeLifeIllustrations illustrations;

    @Override
    public PageResponse<TimelineLibraryItemVO> listLibraryRecords(String types, String q, int page, int size) {
        var codes = EntryType.parse(types).stream().map(EntryType::getCode).collect(Collectors.toSet());
        return queryRecordPage(codes, q, null, null, null, page, size);
    }

    @Override
    public PageResponse<TimelineLibraryItemVO> searchRecords(
        String types,
        String q,
        Long stageId,
        LocalDate from,
        LocalDate to,
        int page,
        int size
    ) {
        RecordDates.validateRange(from, to);
        Set<String> supported = Set.of("diary", "note", "study", "event", "media");
        Set<String> selected = types == null ? supported : new HashSet<>(List.of(types.split(",", -1)));
        if (!supported.containsAll(selected)) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请选择有效的内容类型");
        }
        return queryRecordPage(selected, q, stageId, from, to, page, size);
    }

    private PageResponse<TimelineLibraryItemVO> queryRecordPage(
        Set<String> types,
        String keyword,
        Long stageId,
        LocalDate from,
        LocalDate to,
        int page,
        int size
    ) {
        long userId = CurrentUser.requireUserId();
        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        long total = mapper.countRecords(types, userId, templateUserId, stageId, from, to, keyword);
        long offset = ((long) page - 1) * size;
        List<TimelineLibraryItemVO> records = offset < total
            ? mapper.selectRecords(types, userId, templateUserId, stageId, from, to, keyword, offset, size)
            : List.of();
        return new PageResponse<>(records, page, size, total, Math.ceilDiv(total, size));
    }

    @Override
    public TimelineBoundsVO getNavigationBounds(String types, Long stageId) {
        long userId = CurrentUser.requireUserId();
        var values = new ArrayList<TimelineBoundsVO>();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        for (EntryType type : EntryType.parse(types)) {
            values.add(mapper.selectRecordDateBounds(
                type.getCode(), userId, CurrentUser.getTrialTemplateUserId(), stageId, today
            ));
        }
        if (stageId == null) {
            values.add(mapper.selectProfileDateBounds(userId));
        }
        values.removeIf(Objects::isNull);
        return new TimelineBoundsVO(
            values.stream()
                .map(TimelineBoundsVO::firstDate)
                .filter(Objects::nonNull)
                .min(LocalDate::compareTo)
                .orElse(null),
            values.stream()
                .map(TimelineBoundsVO::lastDate)
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo)
                .orElse(null),
            values.stream()
                .map(TimelineBoundsVO::recentDate)
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo)
                .orElse(null)
        );
    }

    @Override
    public List<TimelineYearOverviewVO> listYearOverviews(Integer from, Integer to, String types, Long stageId) {
        if ((from == null) != (to == null)
            || (from != null
                && (from < 1000 || to > 9999 || from > to || (long) to - from >= 200))) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请提供有效的起止年份，最多查询 200 年");
        }
        int start = from == null ? 1000 : from;
        int end = to == null ? 9999 : to;
        long userId = CurrentUser.requireUserId();
        Set<EntryType> selectedTypes = EntryType.parse(types);
        LocalDate startDate = LocalDate.of(start, 1, 1);
        LocalDate endDate = LocalDate.of(end, 12, 31);
        var buckets = loadPeriodBuckets(
            selectedTypes, TimelineReadMapper.Bucket.YEAR, userId, stageId, startDate, endDate
        );
        var profileMap = profiles.listVisibleTimelineProfiles(start, end).stream()
            .collect(Collectors.toMap(YearProfileVO::year, Function.identity()));
        var years = new TreeSet<Integer>();
        if (stageId == null) {
            years.addAll(profileMap.keySet());
            years.addAll(mapper.selectOwnedMonthProfileYears(userId, start, end));
        }
        var illustratedPreviews = stageId == null
            ? loadIllustratedPreviews(userId, startDate, endDate) : IllustratedPreviews.EMPTY;
        var previews = buckets.previews();
        buckets.counts().values().forEach(typeCounts -> years.addAll(typeCounts.keySet()));
        return years.stream()
            .map(year -> {
                var counts = readBucketCounts(buckets.counts(), year);
                var profile = profileMap.get(year);
                return new TimelineYearOverviewVO(
                    year,
                    profileTitle(profile),
                    profileSummary(profile),
                    profileCoverMediaId(profile),
                    illustratedPreviews.yearCovers().get(year),
                    counts.diaryCount(),
                    counts.studyCount(),
                    counts.eventCount(),
                    counts.hasRecords(),
                    previews.get(year)
                );
            })
            .toList();
    }

    @Override
    public TimelineYearDetailVO getYearDetail(int year, String types, Long stageId, long page, int size) {
        long userId = CurrentUser.requireUserId();
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);
        Set<EntryType> selectedTypes = EntryType.parse(types);
        var buckets = loadPeriodBuckets(
            selectedTypes, TimelineReadMapper.Bucket.MONTH, userId, stageId, start, end
        );
        var previews = buckets.previews();
        var illustratedPreviews = stageId == null
            ? loadIllustratedPreviews(userId, start, end) : IllustratedPreviews.EMPTY;
        if (selectedTypes.contains(EntryType.DIARY)) {
            previews.putAll(illustratedPreviews.monthPreviews());
        }
        var monthProfileMap = monthProfiles.listVisibleTimelineProfiles(year);
        var months = IntStream.rangeClosed(1, 12)
            .mapToObj(month -> {
                var monthProfile = monthProfileMap.get(month);
                var count = readBucketCounts(buckets.counts(), month);
                return new TimelineMonthOverviewVO(
                    month,
                    monthTitle(monthProfile),
                    monthProfile == null ? null : monthProfile.coverMediaId(),
                    monthProfile != null && monthProfile.summary() != null,
                    count.diaryCount(),
                    count.studyCount(),
                    count.eventCount(),
                    count.hasRecords(),
                    previews.get(month)
                );
            })
            .toList();
        long total = months.stream().mapToLong(TimelineMonthOverviewVO::eventCount).sum();
        var pagination = buildPagination(page, size, total);
        var events = loadEntryPage(EntryType.EVENT, userId, stageId, start, end, pagination, true);
        var profile = profiles.listVisibleTimelineProfiles(year, year).stream().findFirst().orElse(null);
        return new TimelineYearDetailVO(
            year,
            profileTitle(profile),
            profileSummary(profile),
            profileCoverMediaId(profile),
            illustratedPreviews.yearCovers().get(year),
            months,
            events,
            pagination
        );
    }

    @Override
    public TimelineMonthDetailVO getMonthDetail(
        int year,
        int month,
        String types,
        Long stageId
    ) {
        YearMonth yearMonth = YearMonth.of(year, month);
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();
        Set<EntryType> selectedTypes = EntryType.parse(types);
        long userId = CurrentUser.requireUserId();
        var buckets = loadPeriodBuckets(
            selectedTypes, TimelineReadMapper.Bucket.DAY, userId, stageId, start, end
        );
        var previews = buckets.previews();
        if (stageId == null && selectedTypes.contains(EntryType.DIARY)) {
            previews.putAll(loadIllustratedPreviews(userId, start, end).dayPreviews());
        }
        Map<Integer, String> weatherByDay = new HashMap<>();
        if (selectedTypes.contains(EntryType.DIARY)) {
            for (var row : mapper.selectDayWeather(
                userId, CurrentUser.getTrialTemplateUserId(), stageId, start, end
            )) {
                weatherByDay.put(row.dayOfMonth(), row.weatherCode());
            }
        }
        var days = IntStream.rangeClosed(1, yearMonth.lengthOfMonth())
            .mapToObj(day -> {
                var count = readBucketCounts(buckets.counts(), day);
                return new TimelineDayOverviewVO(
                    yearMonth.atDay(day),
                    count.diaryCount(),
                    count.studyCount(),
                    count.eventCount(),
                    count.hasRecords(),
                    weatherByDay.get(day),
                    previews.get(day)
                );
            })
            .filter(TimelineDayOverviewVO::hasRecords)
            .toList();
        var profile = monthProfiles.listVisibleTimelineProfiles(year).get(month);
        return new TimelineMonthDetailVO(year, month, monthTitle(profile), days);
    }

    @Override
    public TimelineDayDetailVO getDayDetail(
        LocalDate date,
        String types,
        Long stageId,
        long diaryPage,
        long studyPage,
        long eventPage,
        int size
    ) {
        long userId = CurrentUser.requireUserId();
        var count = loadDayCounts(EntryType.parse(types), userId, stageId, date);
        var diary = buildPagination(diaryPage, size, count.diaryCount());
        var study = buildPagination(studyPage, size, count.studyCount());
        var event = buildPagination(eventPage, size, count.eventCount());
        return new TimelineDayDetailVO(
            date,
            loadEntryPage(EntryType.DIARY, userId, stageId, date, date, diary, false),
            loadEntryPage(EntryType.STUDY, userId, stageId, date, date, study, false),
            loadEntryPage(EntryType.EVENT, userId, stageId, date, date, event, false),
            count,
            new TimelineDayPaginationVO(diary, study, event)
        );
    }

    private TimelineCountsVO loadDayCounts(Set<EntryType> selected, long userId, Long stageId, LocalDate date) {
        Long templateId = CurrentUser.getTrialTemplateUserId();
        Map<EntryType, Long> counts = new EnumMap<>(EntryType.class);
        if (stageId == null && templateId == null) {
            for (var row : mapper.selectOwnedSummaryBuckets(selected, TimelineReadMapper.Bucket.DAY, userId, date, date)) {
                counts.put(row.type(), row.count());
            }
        } else {
            for (EntryType type : selected) {
                counts.put(type, mapper.countVisibleRecordsOnDate(type.getCode(), userId, templateId, stageId, date));
            }
        }
        return new TimelineCountsVO(
            counts.getOrDefault(EntryType.DIARY, 0L),
            counts.getOrDefault(EntryType.STUDY, 0L),
            counts.getOrDefault(EntryType.EVENT, 0L)
        );
    }

    private TimelineCountsVO readBucketCounts(Map<EntryType, Map<Integer, Long>> grouped, int bucket) {
        return new TimelineCountsVO(
            readTypeCount(grouped, EntryType.DIARY, bucket),
            readTypeCount(grouped, EntryType.STUDY, bucket),
            readTypeCount(grouped, EntryType.EVENT, bucket)
        );
    }

    private long readTypeCount(Map<EntryType, Map<Integer, Long>> grouped, EntryType type, int bucket) {
        return grouped.getOrDefault(type, Map.of()).getOrDefault(bucket, 0L);
    }

    private List<TimelineEntrySummaryVO> loadEntryPage(
        EntryType type,
        long userId,
        Long stageId,
        LocalDate start,
        LocalDate end,
        TimelinePaginationVO pagination,
        boolean byDate
    ) {
        if (pagination.page() > pagination.pages()) {
            return List.of();
        }
        return mapper.selectEntryPage(
            type.getCode(),
            userId,
            CurrentUser.getTrialTemplateUserId(),
            stageId,
            start,
            end,
            (pagination.page() - 1) * pagination.pageSize(),
            pagination.pageSize(),
            byDate
        );
    }

    private record PeriodBuckets(
        Map<EntryType, Map<Integer, Long>> counts,
        Map<Integer, TimelineEntrySummaryVO> previews
    ) {
    }

    private PeriodBuckets loadPeriodBuckets(
        Set<EntryType> selectedTypes,
        TimelineReadMapper.Bucket bucket,
        long userId,
        Long stageId,
        LocalDate start,
        LocalDate end
    ) {
        if (stageId == null && CurrentUser.getTrialTemplateUserId() == null) {
            return loadOwnedPeriodBuckets(selectedTypes, bucket, userId, start, end);
        }
        Map<EntryType, Map<Integer, Long>> counts = new EnumMap<>(EntryType.class);
        Map<Integer, TimelineEntrySummaryVO> previews = new HashMap<>();
        for (EntryType type : selectedTypes) {
            Map<Integer, Long> typeCounts = new HashMap<>();
            counts.put(type, typeCounts);
            var rows = mapper.selectPeriodPreviewsWithCounts(
                type.getCode(), bucket, userId, CurrentUser.getTrialTemplateUserId(), stageId, start, end
            );
            for (var row : rows) {
                typeCounts.put(row.bucket(), row.count());
                previews.merge(
                    row.bucket(),
                    row.preview(),
                    (current, candidate) -> preferPreview(
                        current.type(), current.date(), candidate.type(), candidate.date()
                    ) ? current : candidate
                );
            }
        }
        return new PeriodBuckets(counts, previews);
    }

    private PeriodBuckets loadOwnedPeriodBuckets(
        Set<EntryType> types,
        TimelineReadMapper.Bucket bucket,
        long userId,
        LocalDate start,
        LocalDate end
    ) {
        Map<EntryType, Map<Integer, Long>> counts = new EnumMap<>(EntryType.class);
        Map<Integer, SummaryBucket> winners = new HashMap<>();
        for (var row : mapper.selectOwnedSummaryBuckets(types, bucket, userId, start, end)) {
            counts.computeIfAbsent(row.type(), ignored -> new HashMap<>()).put(row.bucket(), row.count());
            winners.merge(row.bucket(), row, (current, candidate) -> preferPreview(
                current.type().getCode(), current.firstDate(), candidate.type().getCode(), candidate.firstDate()
            ) ? current : candidate);
        }

        // 日汇总已按创建时间和 ID 选好同类首条，只为最终显示的预览读取正文和照片。
        Map<EntryType, Map<Long, Integer>> bucketsByPreviewId = new EnumMap<>(EntryType.class);
        for (var winner : winners.values()) {
            bucketsByPreviewId.computeIfAbsent(winner.type(), ignored -> new HashMap<>())
                .put(winner.previewId(), winner.bucket());
        }
        Map<Integer, TimelineEntrySummaryVO> previews = new HashMap<>();
        bucketsByPreviewId.forEach((type, ids) -> {
            for (var entry : mapper.selectOwnedPreviews(type.getCode(), userId, ids.keySet())) {
                previews.put(ids.get(Long.parseLong(entry.id())), entry);
            }
        });
        return new PeriodBuckets(counts, previews);
    }

    // 每个时间段、每种类型至多一个候选。事件优先，其他按日期，同日优先日记。
    private boolean preferPreview(String type, LocalDate date, String otherType, LocalDate otherDate) {
        if ("event".equals(type) || "event".equals(otherType)) {
            return "event".equals(type);
        }
        int byDate = date.compareTo(otherDate);
        return byDate != 0 ? byDate < 0 : "diary".equals(type);
    }

    private IllustratedPreviews loadIllustratedPreviews(long userId, LocalDate start, LocalDate end) {
        var catalog = illustrations.findForCurrentTrial().orElse(null);
        if (catalog == null) {
            return IllustratedPreviews.EMPTY;
        }
        var dates = catalog.datesBetween(start, end);
        if (dates.isEmpty()) {
            return IllustratedPreviews.EMPTY;
        }

        Map<Integer, TimelineEntrySummaryVO> monthPreviews = new HashMap<>();
        Map<Integer, TimelineEntrySummaryVO> dayPreviews = new HashMap<>();
        Map<Integer, LocalDate> yearCovers = new HashMap<>();
        for (var diary : mapper.selectVisibleTemplateDiaryPreviews(userId, CurrentUser.getTrialTemplateUserId(), dates)) {
            LocalDate id = catalog.idForDiary(diary.date(), diary.title());
            if (id == null) {
                continue;
            }
            var preview = diary.withIllustration(id);
            if (catalog.isMonthCover(id)) {
                monthPreviews.put(id.getMonthValue(), preview);
            } else {
                monthPreviews.putIfAbsent(id.getMonthValue(), preview);
            }
            dayPreviews.putIfAbsent(id.getDayOfMonth(), preview);
            if (catalog.isYearCover(id)) {
                yearCovers.put(id.getYear(), id);
            }
        }
        return new IllustratedPreviews(monthPreviews, dayPreviews, yearCovers);
    }

    private record IllustratedPreviews(
        Map<Integer, TimelineEntrySummaryVO> monthPreviews,
        Map<Integer, TimelineEntrySummaryVO> dayPreviews,
        Map<Integer, LocalDate> yearCovers
    ) {
        private static final IllustratedPreviews EMPTY = new IllustratedPreviews(Map.of(), Map.of(), Map.of());
    }

    private static TimelinePaginationVO buildPagination(long page, int size, long total) {
        return new TimelinePaginationVO(page, size, total, Math.ceilDiv(total, size));
    }

    private static String monthTitle(MonthProfileVO profile) {
        return profile == null ? null : profile.title();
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
