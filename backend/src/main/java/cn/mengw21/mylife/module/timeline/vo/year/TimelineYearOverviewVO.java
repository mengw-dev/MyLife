package cn.mengw21.mylife.module.timeline.vo.year;

import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineYearOverviewVO(
    int year,
    String title,
    String summary,
    String coverMediaId,
    long diaryCount,
    long studyCount,
    long eventCount,
    boolean hasRecords,
    TimelineEntrySummaryVO preview
) {
}
