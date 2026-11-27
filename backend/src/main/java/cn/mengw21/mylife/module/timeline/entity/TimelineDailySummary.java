package cn.mengw21.mylife.module.timeline.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

/** 以用户、记录类型和业务日期为组合主键的日汇总，不使用独立自增 ID。 */
@Data
@TableName("timeline_daily_summary")
public class TimelineDailySummary {
    private Long userId;

    private LocalDate recordDate;

    private String recordType;

    private Long recordCount;

    private Long previewRecordId;
}
