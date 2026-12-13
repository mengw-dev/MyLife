package cn.mengw21.mylife.module.timeline.vo;

import cn.mengw21.mylife.module.timeline.util.TimelineSnippetNormalizer;

import java.time.LocalDate;

public record TimelineLibraryItemVO(
    String type,
    String id,
    LocalDate date,
    String title,
    String snippet,
    String coverMediaId
) {
    public TimelineLibraryItemVO {
        snippet = TimelineSnippetNormalizer.normalize(snippet);
    }
}
