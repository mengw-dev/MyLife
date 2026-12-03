package cn.mengw21.mylife.module.study.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;

/** 学习标题和关联的知识笔记均可为空。 */
@Schema(description = "创建 / 修改学习记录请求")
public record StudyRecordSaveRequest(

    @Schema(description = "学习标题（可选）", example = "学习线程池参数")
    @Size(max = 200, message = "学习标题最长 200 字")
    String title,

    @Schema(description = "学习内容", example = "今天学习了线程池的核心参数。")
    @NotBlank(message = "学习内容不能为空")
    @Size(max = 100000, message = "学习内容最长 100000 字")
    String content,

    @Schema(description = "当时理解", example = "理解了核心线程数和最大线程数的区别。")
    @Size(max = 100000, message = "当时理解最长 100000 字")
    String understanding,

    @Schema(description = "遇到的问题", example = "拒绝策略还需要进一步研究。")
    @Size(max = 100000, message = "问题最长 100000 字")
    String questions,

    @Schema(description = "学习日期", example = "2026-11-06")
    @NotNull(message = "学习日期不能为空")
    LocalDate studyDate,

    @Schema(description = "关联知识笔记 ID", example = "100")
    Long noteId,

    @Schema(description = "所属人生阶段 ID", example = "1")
    Long stageId,

    @Schema(description = "修改时必填，取自已读取记录的 version")
    @PositiveOrZero
    Long expectedVersion
) {
}
