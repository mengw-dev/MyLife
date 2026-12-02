package cn.mengw21.mylife.module.knowledge.note.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "知识笔记视图")
public record KnowledgeNoteVO(

    @Schema(description = "笔记 ID", example = "100")
    @JsonSerialize(using = ToStringSerializer.class)
    Long id,

    @Schema(description = "标题", example = "Java 线程池")
    String title,

    @Schema(description = "Markdown 正文")
    String contentMarkdown,

    @Schema(description = "所属分类 ID", example = "10")
    @JsonSerialize(using = ToStringSerializer.class)
    Long categoryId,


    @Schema(description = "相关照片 ID 集合")
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    List<Long> mediaIds,

    @Schema(description = "编辑版本", example = "0")
    long version,

    @Schema(description = "创建时间", example = "2026-11-06T10:00:00Z")
    LocalDateTime createdAt,

    @Schema(description = "修改时间", example = "2026-11-06T10:00:00Z")
    LocalDateTime updatedAt
) {
}
