package cn.mengw21.mylife.module.timeline.vo.shared;

import cn.mengw21.mylife.module.timeline.util.TimelineSnippetNormalizer;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;
import java.time.LocalDateTime;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record TimelineEntrySummaryVO(
    String type,
    String id,
    LocalDate date,
    String title,
    String snippet,
    String stageId,
    String coverMediaId,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    @JsonInclude(JsonInclude.Include.NON_NULL)
    LocalDate illustrationId
) {
    public TimelineEntrySummaryVO {
        snippet = TimelineSnippetNormalizer.normalize(snippet);
    }

    // MyBatis 读取业务记录时还没有匹配内置插图。
    public TimelineEntrySummaryVO(
        String type,
        String id,
        LocalDate date,
        String title,
        String snippet,
        String stageId,
        String coverMediaId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
    ) {
        this(type, id, date, title, snippet, stageId, coverMediaId, createdAt, updatedAt, null);
    }

    public TimelineEntrySummaryVO withIllustration(LocalDate idForIllustration) {
        return new TimelineEntrySummaryVO(
            type, id, date, title, snippet, stageId, coverMediaId, createdAt, updatedAt, idForIllustration
        );
    }
}
