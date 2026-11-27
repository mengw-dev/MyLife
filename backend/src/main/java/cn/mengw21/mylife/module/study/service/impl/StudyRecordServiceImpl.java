package cn.mengw21.mylife.module.study.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNote;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMapper;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import cn.mengw21.mylife.module.study.dto.StudyRecordSaveRequest;
import cn.mengw21.mylife.module.study.entity.StudyRecord;
import cn.mengw21.mylife.module.study.mapper.StudyRecordMapper;
import cn.mengw21.mylife.module.study.service.StudyRecordService;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.Collections;

/**
 * 学习记录服务实现
 */
@Service
@RequiredArgsConstructor
public class StudyRecordServiceImpl implements StudyRecordService {

    private final StudyRecordMapper studyRecordMapper;
    private final KnowledgeNoteMapper noteMapper;
    private final LifeStageMapper stageMapper;
    private final TimelineDailySummaryService timelineSummaries;
    private final AccountWriteLock accountWriteLock;

    @Override
    public PageResponse<StudyRecordVO> page(long pageNo, long pageSize, LocalDate from, LocalDate to,
                                            Long noteId, Long stageId, String keyword) {
        RecordDates.validateRange(from, to);
        Long userId = CurrentUser.requireUserId();

        var query = Wrappers.<StudyRecord>lambdaQuery().eq(StudyRecord::getUserId, userId);
        if (from != null) {
            query.ge(StudyRecord::getStudyDate, from);
        }
        if (to != null) {
            query.le(StudyRecord::getStudyDate, to);
        }
        if (noteId != null) {
            query.eq(StudyRecord::getNoteId, noteId);
        }
        if (stageId != null) {
            query.eq(StudyRecord::getStageId, stageId);
        }
        if (StringUtils.hasText(keyword)) {
            String term = keyword.strip();
            query.and(w -> w.apply("LOCATE({0}, title) > 0", term)
                .or().apply("LOCATE({0}, content) > 0", term)
                .or().apply("LOCATE({0}, understanding) > 0", term)
                .or().apply("LOCATE({0}, questions) > 0", term));
        }
        query.orderByDesc(StudyRecord::getStudyDate).orderByDesc(StudyRecord::getId);

        IPage<StudyRecord> result = studyRecordMapper.selectPage(new Page<>(pageNo, pageSize), query);
        return PageResponse.of(result, record -> toVO(record));
    }

    @Override
    public StudyRecordVO getDetail(Long id) {
        StudyRecord record = requireOwnedStudyRecord(id);
        return toVO(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(StudyRecordSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        // 关联归属校验：笔记 / 阶段（外键只保证存在，归属必须 Service 校验）
        String noteTitle = resolveOwnedNoteTitle(userId, request.noteId());
        requireOwnedStage(userId, request.stageId());

        StudyRecord record = new StudyRecord();
        record.setUserId(userId);
        applyStudyRecordFields(record, request, noteTitle);
        studyRecordMapper.insert(record);

        timelineSummaries.refreshDate(userId, EntryType.STUDY, record.getStudyDate());
        return record.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, StudyRecordSaveRequest request) {
        accountWriteLock.lockCurrentUser();
        StudyRecord record = requireOwnedStudyRecord(id);
        LocalDate previousDate = record.getStudyDate();
        String noteTitle = resolveOwnedNoteTitle(record.getUserId(), request.noteId());
        requireOwnedStage(record.getUserId(), request.stageId());

        // noteId 有值时重写快照；noteId 置空时保留原快照（历史痕迹不丢）
        applyStudyRecordFields(record, request, noteTitle);
        studyRecordMapper.updateById(record);
        timelineSummaries.refreshAfterDateChange(record.getUserId(), EntryType.STUDY, previousDate, record.getStudyDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        accountWriteLock.lockCurrentUser();
        StudyRecord record = requireOwnedStudyRecord(id);
        studyRecordMapper.deleteById(record.getId());
        timelineSummaries.refreshDate(record.getUserId(), EntryType.STUDY, record.getStudyDate());
    }

    /**
     * 校验学习记录存在且属于当前用户（跨用户 → 404）
     */
    private StudyRecord requireOwnedStudyRecord(Long id) {
        Long userId = CurrentUser.requireUserId();
        StudyRecord record = studyRecordMapper.selectOne(
            Wrappers.<StudyRecord>lambdaQuery()
                .eq(StudyRecord::getId, id)
                .eq(StudyRecord::getUserId, userId)
        );
        if (record == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "学习记录不存在");
        }
        return record;
    }

    /**
     * 关联笔记归属校验，返回笔记标题（用于快照）；未关联返回 null
     */
    private String resolveOwnedNoteTitle(Long userId, Long noteId) {
        if (noteId == null) {
            return null;
        }
        KnowledgeNote note = noteMapper.selectOne(
            Wrappers.<KnowledgeNote>lambdaQuery()
                .eq(KnowledgeNote::getId, noteId)
                .eq(KnowledgeNote::getUserId, userId)
        );
        if (note == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "知识笔记不存在");
        }
        return note.getTitle();
    }

    /**
     * 关联阶段归属校验
     */
    private void requireOwnedStage(Long userId, Long stageId) {
        if (stageId == null) {
            return;
        }
        Long count = stageMapper.selectCount(
            Wrappers.<LifeStage>lambdaQuery()
                .eq(LifeStage::getId, stageId)
                .eq(LifeStage::getUserId, userId)
        );
        if (count == 0) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "阶段不存在");
        }
    }

    private void applyStudyRecordFields(StudyRecord record, StudyRecordSaveRequest request, String noteTitleSnapshot) {
        record.setTitle(request.title());
        record.setContent(request.content());
        record.setUnderstanding(request.understanding());
        record.setQuestions(request.questions());
        record.setStudyDate(request.studyDate());
        record.setNoteId(request.noteId());
        // 关联了笔记才覆盖快照；置空时保留原快照
        if (request.noteId() != null) {
            record.setNoteTitleSnapshot(noteTitleSnapshot);
        }
        record.setStageId(request.stageId());
    }

    private StudyRecordVO toVO(StudyRecord record) {
        return new StudyRecordVO(
            record.getId(),
            record.getTitle(),
            record.getContent(),
            record.getUnderstanding(),
            record.getQuestions(),
            record.getStudyDate(),
            record.getNoteId(),
            record.getNoteTitleSnapshot(),
            record.getStageId(),
            record.getCreatedAt(),
            record.getUpdatedAt()
        );
    }
}
