package cn.mengw21.mylife.module.timeline.vo.month;

import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayOverviewVO;

import java.util.List;

public record TimelineMonthDetailVO(
    int year,
    int month,
    List<TimelineDayOverviewVO> days
) {
}
