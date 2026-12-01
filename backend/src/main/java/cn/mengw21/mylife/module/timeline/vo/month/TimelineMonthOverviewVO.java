package cn.mengw21.mylife.module.timeline.vo.month;

import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineMonthOverviewVO(
    int month,
    String title,
    @JsonSerialize(using = ToStringSerializer.class) Long coverMediaId,
    boolean hasSummary,
    long diaryCount,
    long studyCount,
    long eventCount,
    boolean hasRecords,
    TimelineEntrySummaryVO preview
) {
}
