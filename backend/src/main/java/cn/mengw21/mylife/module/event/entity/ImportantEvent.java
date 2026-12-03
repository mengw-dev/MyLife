package cn.mengw21.mylife.module.event.entity;

import cn.mengw21.mylife.common.entity.BaseEntity;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 一条事件最多关联一篇日记；删除日记后事件保留，diary_id 置空。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("important_event")
public class ImportantEvent extends BaseEntity {

    private Long userId;

    private Long version;

    // 完整保存时，可空字段必须写入 null 才能清除已有内容或关联。
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long stageId;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long diaryId;

    private String title;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    private LocalDate eventDate;
}
