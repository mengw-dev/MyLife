package cn.mengw21.mylife.module.timeline.service.impl;

import cn.mengw21.mylife.module.timeline.entity.TimelineDailySummary;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.mapper.TimelineDailySummaryMapper;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class TimelineDailySummaryServiceImpl implements TimelineDailySummaryService {
    private final TimelineDailySummaryMapper summaryMapper;

    @Override
    public void refreshDate(long userId, EntryType type, LocalDate date) {
        var calculated = summaryMapper.selectCalculatedDailySummary(userId, type.getCode(), date);
        if (calculated.recordCount() == 0) {
            summaryMapper.deleteDailySummary(userId, type.getCode(), date);
        } else {
            TimelineDailySummary summary = new TimelineDailySummary();
            summary.setUserId(userId);
            summary.setRecordDate(date);
            summary.setRecordType(type.getCode());
            summary.setRecordCount(calculated.recordCount());
            summary.setPreviewRecordId(calculated.previewRecordId());
            summaryMapper.upsertDailySummary(summary);
        }
    }

    @Override
    public void refreshAfterDateChange(
        long userId,
        EntryType type,
        LocalDate previousDate,
        LocalDate currentDate
    ) {
        if (previousDate.equals(currentDate)) {
            return;
        }
        refreshDate(userId, type, previousDate);
        refreshDate(userId, type, currentDate);
    }
}
