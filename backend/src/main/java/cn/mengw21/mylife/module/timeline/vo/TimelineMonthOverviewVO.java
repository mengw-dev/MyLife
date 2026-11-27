package cn.mengw21.mylife.module.timeline.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineMonthOverviewVO(
    int month,
    long diaryCount,
    long studyCount,
    long eventCount,
    boolean hasRecords,
    TimelineEntrySummaryVO preview
) {
}
