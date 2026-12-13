package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.module.archive.ArchiveRows;

import java.util.List;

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
    record Photo(
        String path,
        String sha256,
        ArchiveRows.Media metadata
    ) {
    }
}
