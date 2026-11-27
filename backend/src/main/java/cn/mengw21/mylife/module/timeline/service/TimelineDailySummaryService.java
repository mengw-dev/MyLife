package cn.mengw21.mylife.module.timeline.service;

import cn.mengw21.mylife.module.timeline.enums.EntryType;

import java.time.LocalDate;

public interface TimelineDailySummaryService {
    void refreshDate(long userId, EntryType type, LocalDate date);

    void refreshAfterDateChange(long userId, EntryType type, LocalDate previousDate, LocalDate currentDate);
}
