package cn.mengw21.mylife.module.timeline.vo;

import cn.mengw21.mylife.module.timeline.util.TimelineSnippetNormalizer;

import java.time.LocalDate;

public record TimelineLibraryItemVO(
    String type,
    String id,
    LocalDate date,
    String title,
    String snippet,
    String coverMediaId,
    LocalDate illustrationId
) {
    public TimelineLibraryItemVO(String type, String id, LocalDate date, String title, String snippet, String coverMediaId) {
        this(type, id, date, title, snippet, coverMediaId, null);
    }

    public TimelineLibraryItemVO withIllustration(LocalDate resourceDate) {
        return new TimelineLibraryItemVO(type, id, date, title, snippet, coverMediaId, resourceDate);
    }

    public TimelineLibraryItemVO {
        snippet = TimelineSnippetNormalizer.normalize(snippet);
    }
}
