package cn.mengw21.mylife.module.knowledge.note.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

/** PUT 完整替换照片关联。 */
@Schema(description = "创建 / 修改知识笔记请求")
public record KnowledgeNoteSaveRequest(

    @Schema(description = "标题", example = "Java 线程池")
    @NotBlank(message = "标题不能为空")
    @Size(max = 200, message = "标题最长 200 字")
    String title,

    @Schema(description = "Markdown 正文", example = "# Java 线程池\n\n线程池的核心参数...")
    @NotBlank(message = "正文不能为空")
    String contentMarkdown,

    @Schema(description = "所属分类 ID", example = "10")
    @NotNull(message = "所属分类不能为空")
    Long categoryId,


    @Schema(description = "相关照片 ID 集合（完整替换）")
    @Size(max = 50, message = "照片最多 50 张")
    List<Long> mediaIds,

    @Schema(description = "编辑时提交打开笔记时的版本", example = "0")
    @PositiveOrZero(message = "笔记版本不能为负数")
    Long expectedVersion
) {
}
