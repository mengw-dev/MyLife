package cn.mengw21.mylife.module.diary.entity;

import cn.mengw21.mylife.module.diary.DiaryWeather;
import cn.mengw21.mylife.common.entity.BaseEntity;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 同一天允许多篇日记；日记日期由用户指定，修改日期后时间线自动调整归属。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("diary")
public class Diary extends BaseEntity {

    private Long userId;

    /** 人生阶段 ID，可空（修改时允许置空，MyBatis-Plus 默认忽略 null 更新，需覆盖策略） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long stageId;

    private String title;

    private String content;

    private LocalDate recordDate;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private DiaryWeather weatherCode;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate trialIllustrationDate;

    private Long version;
}
