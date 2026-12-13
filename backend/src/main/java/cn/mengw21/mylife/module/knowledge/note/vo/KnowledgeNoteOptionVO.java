package cn.mengw21.mylife.module.knowledge.note.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

/** 只用于关联选择与已选项回显，避免读取正文及附件。 */
public record KnowledgeNoteOptionVO(
    @JsonSerialize(using = ToStringSerializer.class) Long id,
    String title,
    LocalDateTime createdAt
) {
}
