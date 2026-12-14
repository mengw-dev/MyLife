package cn.mengw21.mylife.module.knowledge.note.service;

import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.module.knowledge.note.dto.KnowledgeNoteSaveRequest;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteOptionVO;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteVO;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 知识笔记服务
 * <p>
 * 删除策略：删除笔记时保留学习记录（note_id 置空、标题快照不丢）。
 */
public interface KnowledgeNoteService {

    /**
     * 笔记分页查询
     *
     * @param pageNo     页码
     * @param pageSize   每页条数
     * @param keyword    标题/正文关键词，可空
     * @param categoryId 分类筛选，可空
     */
    PageResponse<KnowledgeNoteVO> page(long pageNo, long pageSize, String keyword, Long categoryId);

    PageResponse<KnowledgeNoteOptionVO> pageOptions(long page, long pageSize, String keyword, Long id);

    PageResponse<KnowledgeNoteVO> pageForExport(
        long pageNo,
        long pageSize,
        LocalDate from,
        LocalDate to,
        List<Long> categoryIds
    );

    /** 笔记详情 */
    KnowledgeNoteVO getDetail(Long id);

    /** 创建笔记 */
    Long create(KnowledgeNoteSaveRequest request);

    /** 修改笔记（mediaIds 完整替换照片关联） */
    void update(Long id, KnowledgeNoteSaveRequest request);

    /** 删除笔记：学习记录保留并解除关联，标题快照不丢 */
    void delete(Long id, Long expectedVersion);

    /** 查看某篇笔记的历史学习记录（按学习日期倒序） */
    List<StudyRecordVO> listStudyRecords(Long id, long page, long pageSize);
}
