package cn.mengw21.mylife.module.timeline.mapper;

import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.vo.TimelineBoundsVO;
import cn.mengw21.mylife.module.timeline.vo.LibraryDayMarkVO;
import cn.mengw21.mylife.module.timeline.vo.LibraryPositionVO;
import cn.mengw21.mylife.module.timeline.vo.TimelineLibraryItemVO;
import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Mapper
public interface TimelineReadMapper {
    enum Bucket { YEAR, MONTH, DAY }

    record SummaryBucket(
        EntryType type,
        int bucket,
        long count,
        LocalDate firstDate,
        long previewId
    ) {
    }

    record PeriodPreview(
        int bucket,
        long count,
        TimelineEntrySummaryVO preview
    ) {
    }

    record DayWeather(
        int dayOfMonth,
        String weatherCode,
        long total
    ) {
    }

    record IllustratedDiaryLink(
        String id,
        LocalDate date,
        String title,
        LocalDate illustrationId,
        boolean original
    ) {
    }

    List<IllustratedDiaryLink> selectIllustratedDiaryLinks(
        @Param("userId") long userId,
        @Param("templateUserId") long templateUserId,
        @Param("visibleIds") List<Long> visibleIds,
        @Param("illustrationDate") LocalDate illustrationDate
    );

    record DayCover(
        int dayOfMonth,
        String mediaId
    ) {
    }

    List<DayCover> selectDayCovers(
        @Param("type") String type,
        @Param("userId") long userId,
        @Param("stageId") Long stageId,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end
    );

    List<LocalDate> selectPageDates(
        @Param("types") Set<String> types,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("stageId") Long stageId
    );

    List<DayWeather> selectDayWeather(
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("stageId") Long stageId,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end
    );

    List<LibraryDayMarkVO> selectLibraryDayMarks(
        @Param("types") Set<String> types,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("keyword") String keyword,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to
    );

    LibraryPositionVO selectLibraryPosition(
        @Param("types") Set<String> types,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("keyword") String keyword,
        @Param("date") LocalDate date
    );

    long countRecords(
        @Param("types") Set<String> types,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("stageId") Long stageId,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to,
        @Param("keyword") String keyword
    );

    List<TimelineLibraryItemVO> selectRecords(
        @Param("types") Set<String> types,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("stageId") Long stageId,
        @Param("from") LocalDate from,
        @Param("to") LocalDate to,
        @Param("keyword") String keyword,
        @Param("offset") long offset,
        @Param("limit") int limit
    );

    TimelineBoundsVO selectRecordDateBounds(
        @Param("type") String type,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("stageId") Long stageId,
        @Param("today") LocalDate today
    );

    TimelineBoundsVO selectProfileDateBounds(@Param("userId") long userId);

    List<Integer> selectOwnedMonthProfileYears(
        @Param("userId") long userId,
        @Param("startYear") int startYear,
        @Param("endYear") int endYear
    );

    List<SummaryBucket> selectOwnedSummaryBuckets(
        @Param("types") Set<EntryType> types,
        @Param("bucket") Bucket bucket,
        @Param("userId") long userId,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end
    );

    List<TimelineEntrySummaryVO> selectOwnedPreviews(
        @Param("type") String type,
        @Param("userId") long userId,
        @Param("ids") Set<Long> ids
    );

    long countVisibleRecordsOnDate(
        @Param("type") String type,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("stageId") Long stageId,
        @Param("date") LocalDate date
    );

    List<TimelineEntrySummaryVO> selectEntryPage(
        @Param("type") String type,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("stageId") Long stageId,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end,
        @Param("offset") long offset,
        @Param("limit") int limit,
        @Param("byDate") boolean byDate
    );

    List<TimelineEntrySummaryVO> selectVisibleIllustratedDiaries(
        @Param("userId") long userId,
        @Param("templateUserId") long templateUserId,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end,
        @Param("dates") List<LocalDate> dates
    );

    List<PeriodPreview> selectPeriodPreviewsWithCounts(
        @Param("type") String type,
        @Param("bucket") Bucket bucket,
        @Param("userId") long userId,
        @Param("templateUserId") Long templateUserId,
        @Param("stageId") Long stageId,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end
    );
}
