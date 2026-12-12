package cn.mengw21.mylife.module.diary.draft;

import cn.mengw21.mylife.module.diary.DiaryWeather;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record DiaryDraftFields(
    @NotNull @Size(max = 200) String title,
    @NotNull @Size(max = 100000) String content,
    @NotNull LocalDate recordDate,
    DiaryWeather weatherCode,
    @Positive @JsonSerialize(using = ToStringSerializer.class) Long stageId,
    @NotNull @Size(max = 50) @JsonSerialize(contentUsing = ToStringSerializer.class)
    List<@NotNull @Positive Long> mediaIds,
    @PositiveOrZero Long baseVersion
) {
}
