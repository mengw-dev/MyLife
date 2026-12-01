package cn.mengw21.mylife.module.timeline.vo.month;

import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayOverviewVO;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

public record TimelineMonthDetailVO(
    int year,
    int month,
    @JsonInclude(JsonInclude.Include.ALWAYS) String title,
    List<TimelineDayOverviewVO> days
) {
}
