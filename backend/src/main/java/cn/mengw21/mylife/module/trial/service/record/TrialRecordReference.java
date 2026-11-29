package cn.mengw21.mylife.module.trial.service.record;

/** 可见 ID 用于接口，记录 ID 用于读写实际业务行。 */
public record TrialRecordReference(
    long recordId,
    long visibleId,
    long ownerUserId
) {
    public boolean isOwnedBy(long userId) {
        return ownerUserId == userId;
    }
}
