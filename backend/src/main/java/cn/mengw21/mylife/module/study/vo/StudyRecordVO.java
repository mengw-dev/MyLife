package cn.mengw21.mylife.module.study.vo;

import cn.mengw21.mylife.module.study.entity.StudyRecord;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "学习记录视图")
public record StudyRecordVO(

    @Schema(description = "学习记录 ID", example = "100")
    @JsonSerialize(using = ToStringSerializer.class)
    Long id,

    @Schema(description = "编辑版本")
    Long version,

    @Schema(description = "学习标题")
    String title,

    @Schema(description = "学习内容")
    String content,

    @Schema(description = "当时理解")
    String understanding,

    @Schema(description = "遇到的问题")
    String questions,

    @Schema(description = "学习日期", example = "2026-11-06")
    LocalDate studyDate,

    @Schema(description = "关联知识笔记 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    Long noteId,

    @Schema(description = "笔记标题快照")
    String noteTitleSnapshot,

    @Schema(description = "所属人生阶段 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    Long stageId,


    @Schema(description = "创建时间", example = "2026-11-06T10:00:00Z")
    LocalDateTime createdAt,

    @Schema(description = "修改时间", example = "2026-11-06T10:00:00Z")
    LocalDateTime updatedAt
) {

    public static StudyRecordVO from(StudyRecord record) {
        return from(record.getId(), record, true);
    }

    public static StudyRecordVO from(Long visibleId, StudyRecord record, boolean ownRecord) {
        return new StudyRecordVO(
            visibleId,
            record.getVersion(),
            record.getTitle(),
            record.getContent(),
            record.getUnderstanding(),
            record.getQuestions(),
            record.getStudyDate(),
            ownRecord ? record.getNoteId() : null,
            ownRecord ? record.getNoteTitleSnapshot() : null,
            ownRecord ? record.getStageId() : null,
            record.getCreatedAt(),
            record.getUpdatedAt()
        );
    }
}
