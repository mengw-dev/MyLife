package cn.mengw21.mylife.module.timeline.vo.year;

import cn.mengw21.mylife.module.timeline.vo.month.TimelineMonthOverviewVO;
import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;
import cn.mengw21.mylife.module.timeline.vo.shared.TimelinePaginationVO;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.util.List;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineYearDetailVO(
    int year,
    String title,
    String summary,
    String coverMediaId,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    LocalDate illustrationId,
    List<TimelineMonthOverviewVO> months,
    List<TimelineEntrySummaryVO> events,
    TimelinePaginationVO eventPagination
) {
}
