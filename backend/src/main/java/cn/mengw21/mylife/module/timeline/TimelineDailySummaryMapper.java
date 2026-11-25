package cn.mengw21.mylife.module.timeline;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
interface TimelineDailySummaryMapper {
    record DailySummary(long recordCount, Long previewRecordId) {}

    DailySummary selectDailySummary(@Param("userId") long userId, @Param("type") String type,
                                    @Param("date") LocalDate date);

    void upsertDailySummary(@Param("userId") long userId, @Param("type") String type,
                            @Param("date") LocalDate date, @Param("summary") DailySummary summary);

    void deleteDailySummary(@Param("userId") long userId, @Param("type") String type,
                            @Param("date") LocalDate date);
}
