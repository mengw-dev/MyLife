package cn.mengw21.mylife.module.timeline;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class TimelineDailySummaryService {
    private final TimelineDailySummaryMapper summaryMapper;

    public void refreshDate(long userId, EntryType type, LocalDate date) {
        var summary = summaryMapper.selectDailySummary(userId, type.code, date);
        if (summary.recordCount() == 0) {
            summaryMapper.deleteDailySummary(userId, type.code, date);
        } else {
            summaryMapper.upsertDailySummary(userId, type.code, date, summary);
        }
    }

    public void refreshAfterDateChange(long userId, EntryType type, LocalDate previousDate, LocalDate currentDate) {
        if (previousDate.equals(currentDate)) {
            return;
        }
        refreshDate(userId, type, previousDate);
        refreshDate(userId, type, currentDate);
    }
}
