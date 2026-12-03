package cn.mengw21.mylife.module.trash.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 固定的业务表映射，仅用于内部 SQL；请求不能指定表名或列名。 */
@Getter
@RequiredArgsConstructor
public enum DeletedRecordType {
    DIARY("diary_media", "diary_id"),
    STUDY(null, null),
    EVENT("event_media", "event_id"),
    NOTE("knowledge_note_media", "note_id");

    private final String mediaTable;
    private final String linkColumn;
}
