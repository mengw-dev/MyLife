package cn.mengw21.mylife.module.diary.dto;

import cn.mengw21.mylife.module.diary.DiaryWeather;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** 记录日期决定时间线归属。PUT 完整替换照片关联。 */
@Schema(description = "创建 / 修改日记请求")
public record DiarySaveRequest(

    @Schema(description = "标题", example = "今天的记录")
    @NotBlank(message = "标题不能为空")
    @Size(max = 200, message = "标题最长 200 字")
    String title,

    @Schema(description = "正文", example = "今天学习了 Spring Boot。")
    @NotBlank(message = "正文不能为空")
    @Size(max = 100000, message = "正文最长 100000 字")
    String content,

    @Schema(description = "记录日期", example = "2026-11-06")
    @NotNull(message = "记录日期不能为空")
    LocalDate recordDate,
    DiaryWeather weatherCode,

    @Schema(description = "所属人生阶段 ID", example = "1")
    Long stageId,


    @Schema(description = "相关照片 ID 集合（完整替换）", example = "[\"100\",\"101\"]")
    @Size(max = 50, message = "照片最多 50 张")
    List<Long> mediaIds,

    @Schema(description = "修改时必填的日记版本，取自详情的 version", example = "0")
    @PositiveOrZero
    Long expectedVersion,

    @Schema(description = "修改体验日记时移除内置插图，省略则保留")
    Boolean removeIllustration
) {
}
