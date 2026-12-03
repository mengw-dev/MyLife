package cn.mengw21.mylife.module.event.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import jakarta.validation.constraints.PositiveOrZero;

import java.time.LocalDate;
import java.util.List;

/** 创建和修改共用字段。修改时，未提供照片 ID 或传空集合都会清除旧关联。 */
@Schema(description = "创建 / 修改重要事件请求")
public record ImportantEventSaveRequest(

    @Schema(description = "事件标题", example = "完成 MyLife 基础设计")
    @NotBlank(message = "事件标题不能为空")
    @Size(max = 200, message = "事件标题最长 200 字")
    String title,

    @Schema(description = "事件日期", example = "2026-11-06")
    @NotNull(message = "事件日期不能为空")
    LocalDate eventDate,

    @Schema(description = "事件描述", example = "完成个人生活记录系统的设计。")
    @Size(max = 100000, message = "事件描述最长 100000 字")
    String description,

    @Schema(description = "所属人生阶段 ID", example = "1")
    Long stageId,

    @Schema(description = "关联日记 ID", example = "100")
    Long diaryId,

    @Schema(description = "相关照片 ID 集合（完整替换）")
    @Size(max = 50, message = "照片最多 50 张")
    List<Long> mediaIds,

    @Schema(description = "修改时必填，取自已读取记录的 version")
    @PositiveOrZero
    Long expectedVersion
) {
}
