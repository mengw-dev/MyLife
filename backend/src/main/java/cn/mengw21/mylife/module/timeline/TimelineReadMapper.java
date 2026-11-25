package cn.mengw21.mylife.module.timeline;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Mapper
interface TimelineReadMapper {
    enum Bucket { YEAR, MONTH, DAY }

    record BucketCount(int bucket, long count) {}

    long countRecords(@Param("types") Set<String> types,
                      @Param("userId") long userId, @Param("keyword") String keyword);

    List<TimelineData.LibraryItem> selectRecords(@Param("types") Set<String> types,
                                               @Param("userId") long userId, @Param("keyword") String keyword,
                                               @Param("offset") long offset, @Param("limit") int limit);

    TimelineData.Bounds selectRecordDateBounds(@Param("type") String type, @Param("userId") long userId,
                               @Param("today") LocalDate today);

    TimelineData.Bounds selectYearProfileDateBounds(@Param("userId") long userId);

    List<BucketCount> sumDailyRecordCountsByBucket(@Param("type") String type, @Param("bucket") Bucket bucket,
                                                   @Param("userId") long userId, @Param("start") LocalDate start,
                                                   @Param("end") LocalDate end);

    List<TimelineData.Entry> selectEntryPage(@Param("type") String type, @Param("userId") long userId,
                                    @Param("start") LocalDate start, @Param("end") LocalDate end,
                                    @Param("offset") long offset, @Param("limit") int limit,
                                    @Param("byDate") boolean byDate);

    List<TimelineData.Entry> selectPeriodPreviewCandidates(@Param("type") String type, @Param("bucket") Bucket bucket,
                                                            @Param("userId") long userId, @Param("start") LocalDate start,
                                                            @Param("end") LocalDate end);
}
