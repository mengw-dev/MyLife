package cn.mengw21.mylife.module.importdata.archive;

import cn.mengw21.mylife.module.diary.vo.DiaryVO;
import cn.mengw21.mylife.module.event.vo.ImportantEventVO;
import cn.mengw21.mylife.module.knowledge.category.vo.KnowledgeCategoryVO;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteVO;
import cn.mengw21.mylife.module.media.vo.MediaVO;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import cn.mengw21.mylife.module.stage.vo.LifeStageVO;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;
import cn.mengw21.mylife.module.yearprofile.vo.YearProfileVO;

import java.util.List;

record ArchiveManifest(
    int schemaVersion,
    List<DiaryVO> diaries,
    List<StudyRecordVO> studyRecords,
    List<ImportantEventVO> events,
    List<KnowledgeNoteVO> knowledgeNotes,
    List<YearProfileVO> yearProfiles,
    List<MonthProfileVO> monthProfiles,
    List<LifeStageVO> lifeStages,
    List<KnowledgeCategoryVO> knowledgeCategories,
    List<Photo> photos
) {
    record Photo(
        String path,
        String sha256,
        MediaVO metadata
    ) {
    }
}
