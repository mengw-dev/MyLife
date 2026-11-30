package cn.mengw21.mylife.module.timeline.vo.year;

import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineYearOverviewVO(
    int year,
    String title,
    String summary,
    String coverMediaId,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    LocalDate illustrationId,
    long diaryCount,
    long studyCount,
    long eventCount,
    boolean hasRecords,
    TimelineEntrySummaryVO preview
) {
}
