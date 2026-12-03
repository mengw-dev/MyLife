package cn.mengw21.mylife.module.trash.model;

import java.time.LocalDate;

public record DeletedRecordReference(
    DeletedRecordType recordType,
    long recordId,
    LocalDate recordDate
) {
}
