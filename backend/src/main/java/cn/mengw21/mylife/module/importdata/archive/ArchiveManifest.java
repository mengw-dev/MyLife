package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.module.archive.ArchiveRows;

import java.util.List;
import java.util.Map;

record ArchiveManifest(
    int schemaVersion,
    List<ArchiveRows.Diary> diaries,
    List<ArchiveRows.StudyRecord> studyRecords,
    List<ArchiveRows.ImportantEvent> events,
    List<ArchiveRows.KnowledgeNote> knowledgeNotes,
    List<ArchiveRows.YearProfile> yearProfiles,
    List<ArchiveRows.MonthProfile> monthProfiles,
    List<ArchiveRows.LifeStage> lifeStages,
    List<ArchiveRows.KnowledgeCategory> knowledgeCategories,
    List<Photo> photos
) {
    /** 计数表示包内条目数，含本次跳过的回顾；只在校验成功或完整指纹命中回执后使用。 */
    Map<String, Integer> recordCounts() {
        return Map.of(
            "photos", photos.size(),
            "lifeStages", lifeStages.size(),
            "knowledgeCategories", categoryCount(knowledgeCategories),
            "knowledgeNotes", knowledgeNotes.size(),
            "diaries", diaries.size(),
            "studyRecords", studyRecords.size(),
            "events", events.size(),
            "yearProfiles", yearProfiles.size(),
            "monthProfiles", monthProfiles.size()
        );
    }

    private static int categoryCount(List<ArchiveRows.KnowledgeCategory> categories) {
        if (categories == null) return 0;
        int count = categories.size();
        for (var category : categories) {
            count += categoryCount(category.children());
        }
        return count;
    }

    record Photo(
        String path,
        String sha256,
        ArchiveRows.Media metadata
    ) {
    }
}
