package cn.mengw21.mylife.module.timeline;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;

import java.util.EnumSet;
import java.util.Set;

// SQL identifiers are fixed here. Request data is used only as bound parameters.
enum EntryType {
    DIARY("diary", "diary", "record_date", "content", "diary_tag", "diary_id", "diary_media"),
    STUDY("study", "study_record", "study_date", "content", "study_record_tag", "record_id", null),
    EVENT("event", "important_event", "event_date", "description", "important_event_tag", "event_id", "event_media");

    final String code;
    final String table;
    final String dateColumn;
    final String textColumn;
    final String tagTable;
    final String relationColumn;
    final String mediaTable;

    EntryType(String code, String table, String dateColumn, String textColumn,
              String tagTable, String relationColumn, String mediaTable) {
        this.code = code;
        this.table = table;
        this.dateColumn = dateColumn;
        this.textColumn = textColumn;
        this.tagTable = tagTable;
        this.relationColumn = relationColumn;
        this.mediaTable = mediaTable;
    }

    static Set<EntryType> parse(String types) {
        if (types == null) {
            return EnumSet.allOf(EntryType.class);
        }
        EnumSet<EntryType> selected = EnumSet.noneOf(EntryType.class);
        for (String code : types.split(",", -1)) {
            EntryType type = switch (code) {
                case "diary" -> DIARY;
                case "study" -> STUDY;
                case "event" -> EVENT;
                default -> throw new BusinessException(ApiResponse.PARAM_ERROR, "无效的记录类型");
            };
            selected.add(type);
        }
        return selected;
    }
}
