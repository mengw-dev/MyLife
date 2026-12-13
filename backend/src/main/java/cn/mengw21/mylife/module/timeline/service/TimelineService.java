package cn.mengw21.mylife.module.timeline.service;

import cn.mengw21.mylife.module.timeline.vo.TimelineBoundsVO;
import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayDetailVO;
import cn.mengw21.mylife.module.timeline.vo.month.TimelineMonthDetailVO;
import cn.mengw21.mylife.module.timeline.vo.year.TimelineYearDetailVO;
import cn.mengw21.mylife.module.timeline.vo.year.TimelineYearOverviewVO;

import java.time.LocalDate;
import java.util.List;

public interface TimelineService {
    TimelineBoundsVO getNavigationBounds(String types, Long stageId);

    List<TimelineYearOverviewVO> listYearOverviews(
        Integer from,
        Integer to,
        String types,
        Long stageId
    );

    TimelineYearDetailVO getYearDetail(
        int year,
        String types,
        Long stageId,
        long page,
        int size
    );

    TimelineMonthDetailVO getMonthDetail(
        int year,
        int month,
        String types,
        Long stageId
    );

    TimelineDayDetailVO getDayDetail(
        LocalDate date,
        String types,
        Long stageId,
        long diaryPage,
        long studyPage,
        long eventPage,
        int size
    );
}
