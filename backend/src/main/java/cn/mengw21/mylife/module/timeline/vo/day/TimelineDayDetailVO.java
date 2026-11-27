package cn.mengw21.mylife.module.timeline.vo.day;

import cn.mengw21.mylife.module.timeline.vo.shared.TimelineCountsVO;
import cn.mengw21.mylife.module.timeline.vo.shared.TimelineEntrySummaryVO;

import java.time.LocalDate;
import java.util.List;

public record TimelineDayDetailVO(
    LocalDate date,
    List<TimelineEntrySummaryVO> diaries,
    List<TimelineEntrySummaryVO> studyRecords,
    List<TimelineEntrySummaryVO> events,
    TimelineCountsVO counts,
    TimelineDayPaginationVO pagination
) {
}
