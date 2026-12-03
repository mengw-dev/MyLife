package cn.mengw21.mylife.module.event.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "重要事件视图")
public record ImportantEventVO(

    @Schema(description = "事件 ID", example = "100")
    @JsonSerialize(using = ToStringSerializer.class)
    Long id,

    @Schema(description = "编辑版本")
    Long version,

    @Schema(description = "事件标题")
    String title,

    @Schema(description = "事件日期", example = "2026-11-06")
    LocalDate eventDate,

    @Schema(description = "事件描述")
    String description,

    @Schema(description = "所属人生阶段 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    Long stageId,

    @Schema(description = "关联日记 ID")
    @JsonSerialize(using = ToStringSerializer.class)
    Long diaryId,

    @Schema(description = "相关照片 ID 集合")
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    List<Long> mediaIds,

    @Schema(description = "创建时间", example = "2026-11-06T10:00:00Z")
    LocalDateTime createdAt,

    @Schema(description = "修改时间", example = "2026-11-06T10:00:00Z")
    LocalDateTime updatedAt
) {
}
