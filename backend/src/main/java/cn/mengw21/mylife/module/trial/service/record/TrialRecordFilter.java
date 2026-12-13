package cn.mengw21.mylife.module.trial.service.record;

import java.time.LocalDate;

public record TrialRecordFilter(
    LocalDate from,
    LocalDate to,
    Long stageId,
    Long noteId,
    String keyword,
    boolean ownedOnly
) {
    public TrialRecordFilter(LocalDate from, LocalDate to, Long stageId, Long noteId, String keyword) {
        this(from, to, stageId, noteId, keyword, false);
    }
}
