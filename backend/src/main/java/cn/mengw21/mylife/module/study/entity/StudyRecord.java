package cn.mengw21.mylife.module.study.entity;

import cn.mengw21.mylife.common.entity.BaseEntity;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 与知识笔记分开存储：一篇笔记可关联多条学习记录；
 * 删除笔记后 note_id 置空但保留 note_title_snapshot 标题快照。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("study_record")
public class StudyRecord extends BaseEntity {

    private Long userId;

    private Long version;

    /** 关联知识笔记 ID，可空（修改时允许置空） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long noteId;

    /** 笔记标题快照（笔记删除后保留，修改时允许更新） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String noteTitleSnapshot;

    /** 人生阶段 ID，可空（修改时允许置空） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long stageId;

    /** 学习标题，可选（修改时允许清空） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String title;

    private String content;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String understanding;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String questions;

    private LocalDate studyDate;
}
