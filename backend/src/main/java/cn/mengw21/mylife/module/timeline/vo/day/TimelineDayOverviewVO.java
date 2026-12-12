package cn.mengw21.mylife.module.timeline.vo.day;

import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineDayOverviewVO(
    LocalDate date,
    long diaryCount,
    long studyCount,
    long eventCount,
    boolean hasRecords,
    String weatherCode,
    TimelineEntrySummaryVO preview
) {
}
