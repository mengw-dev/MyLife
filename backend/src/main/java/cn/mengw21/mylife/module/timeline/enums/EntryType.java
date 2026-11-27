package cn.mengw21.mylife.module.timeline.enums;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;

import java.util.EnumSet;
import java.util.Set;

public enum EntryType {
    DIARY("diary"),
    STUDY("study"),
    EVENT("event");

    private final String code;

    EntryType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static Set<EntryType> parse(String types) {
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
