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
    LocalDateTime updatedAt
) {
    public TimelineEntrySummaryVO {
        snippet = TimelineSnippetNormalizer.normalize(snippet);
    }
}
