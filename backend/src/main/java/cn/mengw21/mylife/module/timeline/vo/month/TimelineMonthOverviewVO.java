package cn.mengw21.mylife.module.timeline.vo.month;

import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineMonthOverviewVO(
    int month,
    String title,
    long diaryCount,
    long studyCount,
    long eventCount,
    boolean hasRecords,
    TimelineEntrySummaryVO preview
) {
}
