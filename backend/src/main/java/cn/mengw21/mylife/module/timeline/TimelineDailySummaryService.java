package cn.mengw21.mylife.module.timeline;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class TimelineDailySummaryService {
    private final UserMapper userMapper;
    private final TimelineDailySummaryMapper summaryMapper;

    /** 在读取原记录前加锁，与注销流程使用相同的加锁顺序。 */
    public void lockUserForRecordWrite(long userId) {
        if (userMapper.selectUserIdForUpdate(userId) == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "账号已失效，请重新登录");
        }
    }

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
