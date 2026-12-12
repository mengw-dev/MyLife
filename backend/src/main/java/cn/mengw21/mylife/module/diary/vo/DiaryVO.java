package cn.mengw21.mylife.module.diary.vo;

import cn.mengw21.mylife.module.diary.DiaryWeather;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "日记视图")
public record DiaryVO(

    @Schema(description = "日记 ID", example = "100")
    @JsonSerialize(using = ToStringSerializer.class)
    Long id,

    @Schema(description = "标题", example = "今天的记录")
    String title,

    @Schema(description = "正文")
    String content,

    @Schema(description = "记录日期", example = "2026-11-06")
    LocalDate recordDate,
    DiaryWeather weatherCode,

    @Schema(description = "所属人生阶段 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    Long stageId,


    @Schema(description = "相关照片 ID 集合")
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    List<Long> mediaIds,

    @Schema(description = "随内置体验模板发布的插图 ID")
    LocalDate illustrationId,

    @Schema(description = "编辑时提交为 expectedVersion", example = "0")
    long version,

    @Schema(description = "创建时间", example = "2026-11-06T10:00:00Z")
    LocalDateTime createdAt,

    @Schema(description = "修改时间", example = "2026-11-06T10:00:00Z")
    LocalDateTime updatedAt
) {
}
