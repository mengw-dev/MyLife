package cn.mengw21.mylife.module.knowledge.note.draft;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

public record KnowledgeNoteDraftFields(
    @NotNull @Size(max = 200) String title,
    @NotNull @Size(max = 100000) String contentMarkdown,
    @Positive @JsonSerialize(using = ToStringSerializer.class) Long categoryId,
    @NotNull @Size(max = 50) @JsonSerialize(contentUsing = ToStringSerializer.class)
    List<@NotNull @Positive Long> mediaIds,
    @PositiveOrZero Long baseVersion
) {
}
