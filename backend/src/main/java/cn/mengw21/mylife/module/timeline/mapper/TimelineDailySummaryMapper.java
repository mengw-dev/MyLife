package cn.mengw21.mylife.module.timeline.mapper;

import cn.mengw21.mylife.module.timeline.entity.TimelineDailySummary;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
public interface TimelineDailySummaryMapper {
    record CalculatedDailySummary(
        long recordCount,
        Long previewRecordId
    ) {
    }

    CalculatedDailySummary selectCalculatedDailySummary(
        @Param("userId") long userId,
        @Param("type") String type,
        @Param("date") LocalDate date
    );

    void upsertDailySummary(@Param("summary") TimelineDailySummary summary);

    void deleteDailySummary(
        @Param("userId") long userId,
        @Param("type") String type,
        @Param("date") LocalDate date
    );
}
