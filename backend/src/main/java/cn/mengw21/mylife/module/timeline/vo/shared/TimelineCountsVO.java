package cn.mengw21.mylife.module.timeline.vo.shared;

public record TimelineCountsVO(
    long diaryCount,
    long studyCount,
    long eventCount
) {
    public boolean hasRecords() {
        return diaryCount + studyCount + eventCount > 0;
    }
}
