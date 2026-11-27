package cn.mengw21.mylife.module.timeline.service;

import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.module.timeline.vo.TimelineBoundsVO;
import cn.mengw21.mylife.module.timeline.vo.TimelineLibraryItemVO;
import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayDetailVO;
import cn.mengw21.mylife.module.timeline.vo.day.TimelineDayOverviewVO;
import cn.mengw21.mylife.module.timeline.vo.year.TimelineYearDetailVO;
import cn.mengw21.mylife.module.timeline.vo.year.TimelineYearOverviewVO;

import java.time.LocalDate;
import java.util.List;

public interface TimelineService {
    PageResponse<TimelineLibraryItemVO> listLibraryRecords(
        String types,
        String q,
        int page,
        int size
    );

    PageResponse<TimelineLibraryItemVO> searchRecords(
        String types,
        String q,
        int page,
        int size
    );

    TimelineBoundsVO getNavigationBounds(String types);

    List<TimelineYearOverviewVO> listYearOverviews(
        Integer from,
        Integer to,
        String types
    );

    TimelineYearDetailVO getYearDetail(
        int year,
        String types,
        long page,
        int size
    );

    List<TimelineDayOverviewVO> listMonthDayOverviews(
        int year,
        int month,
        String types
    );

    TimelineDayDetailVO getDayDetail(
        LocalDate date,
        String types,
        long diaryPage,
        long studyPage,
        long eventPage,
        int size
    );
}
