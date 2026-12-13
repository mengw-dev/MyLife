package cn.mengw21.mylife.module.exportdata.archive;

import cn.mengw21.mylife.module.archive.ArchiveRows;
import cn.mengw21.mylife.module.diary.vo.DiaryVO;
import cn.mengw21.mylife.module.event.vo.ImportantEventVO;
import cn.mengw21.mylife.module.knowledge.category.vo.KnowledgeCategoryVO;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteVO;
import cn.mengw21.mylife.module.media.vo.MediaVO;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import cn.mengw21.mylife.module.stage.vo.LifeStageVO;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;
import cn.mengw21.mylife.module.yearprofile.vo.YearProfileVO;
import cn.mengw21.mylife.module.yearprofile.highlight.YearHighlightVO;

/** 显式映射避免页面新增字段自动进入长期保存的资料包。 */
final class ArchiveRowMapping {
    private ArchiveRowMapping() {
    }

    static ArchiveRows.Diary diary(DiaryVO row) {
        return new ArchiveRows.Diary(
            row.id(),
            row.title(),
            row.content(),
            row.recordDate(),
            row.weatherCode(),
            row.stageId(),
            row.mediaIds(),
            row.illustrationId(),
            row.version(),
            row.createdAt(),
            row.updatedAt()
        );
    }

    static ArchiveRows.ImportantEvent importantEvent(ImportantEventVO row) {
        return new ArchiveRows.ImportantEvent(
            row.id(),
            row.version(),
            row.title(),
            row.eventDate(),
            row.description(),
            row.stageId(),
            row.diaryId(),
            row.mediaIds(),
            row.createdAt(),
            row.updatedAt()
        );
    }

    static ArchiveRows.KnowledgeCategory knowledgeCategory(KnowledgeCategoryVO row) {
        return new ArchiveRows.KnowledgeCategory(
            row.id(),
            row.name(),
            row.parentId(),
            row.sortOrder(),
            row.children() == null ? null : row.children().stream().map(ArchiveRowMapping::knowledgeCategory).toList()
        );
    }

    static ArchiveRows.KnowledgeNote knowledgeNote(KnowledgeNoteVO row) {
        return new ArchiveRows.KnowledgeNote(
            row.id(),
            row.title(),
            row.contentMarkdown(),
            row.categoryId(),
            row.mediaIds(),
            row.version(),
            row.createdAt(),
            row.updatedAt()
        );
    }

    static ArchiveRows.Media media(MediaVO row) {
        return new ArchiveRows.Media(
            row.id(),
            row.originalName(),
            row.mimeType(),
            row.sizeBytes(),
            row.description(),
            row.takenDate(),
            row.width(),
            row.height(),
            row.createdAt(),
            row.templatePhoto()
        );
    }

    static ArchiveRows.MonthProfile monthProfile(MonthProfileVO row) {
        return new ArchiveRows.MonthProfile(
            row.year(),
            row.month(),
            row.title(),
            row.summary(),
            row.coverMediaId(),
            row.version()
        );
    }

    static ArchiveRows.LifeStage lifeStage(LifeStageVO row) {
        return new ArchiveRows.LifeStage(
            row.id(),
            row.name(),
            row.startDate(),
            row.endDate(),
            row.description(),
            row.coverMediaId(),
            row.sortOrder(),
            row.mediaIds(),
            row.createdAt(),
            row.updatedAt()
        );
    }

    static ArchiveRows.StudyRecord studyRecord(StudyRecordVO row) {
        return new ArchiveRows.StudyRecord(
            row.id(),
            row.version(),
            row.title(),
            row.content(),
            row.understanding(),
            row.questions(),
            row.studyDate(),
            row.noteId(),
            row.noteTitleSnapshot(),
            row.stageId(),
            row.createdAt(),
            row.updatedAt()
        );
    }

    static ArchiveRows.YearProfile yearProfile(YearProfileVO row) {
        return new ArchiveRows.YearProfile(
            row.id(),
            row.year(),
            row.title(),
            row.summary(),
            row.coverMediaId(),
            row.createdAt(),
            row.updatedAt(),
            row.version(),
            row.highlights() == null ? null : row.highlights().stream().map(ArchiveRowMapping::yearHighlight).toList()
        );
    }

    static ArchiveRows.YearHighlight yearHighlight(YearHighlightVO row) {
        return new ArchiveRows.YearHighlight(
            row.type(),
            row.id(),
            row.title(),
            row.date()
        );
    }
}
