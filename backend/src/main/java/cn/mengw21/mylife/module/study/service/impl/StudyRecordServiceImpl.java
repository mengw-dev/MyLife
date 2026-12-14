package cn.mengw21.mylife.module.study.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.util.RecordVersions;
import cn.mengw21.mylife.module.record.creation.RecordCreationService;
import cn.mengw21.mylife.module.record.creation.RecordCreationService.RecordType;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.trash.model.DeletedRecordType;
import cn.mengw21.mylife.module.trash.service.DeletedRecordService;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNote;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMapper;
import cn.mengw21.mylife.module.stage.service.LifeStageOwnershipGuard;
import cn.mengw21.mylife.module.study.dto.StudyRecordSaveRequest;
import cn.mengw21.mylife.module.study.entity.StudyRecord;
import cn.mengw21.mylife.module.study.mapper.StudyRecordMapper;
import cn.mengw21.mylife.module.study.service.StudyRecordService;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.timeline.service.TimelineDailySummaryService;
import cn.mengw21.mylife.module.trial.service.record.TrialRecordFilter;
import cn.mengw21.mylife.module.trial.service.record.TrialRecordReference;
import cn.mengw21.mylife.module.trial.service.record.TrialRecordService;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;

/**
 * 学习记录服务实现
 */
@Service
@RequiredArgsConstructor
public class StudyRecordServiceImpl implements StudyRecordService {

    private final StudyRecordMapper studyRecordMapper;
    private final KnowledgeNoteMapper noteMapper;
    private final LifeStageOwnershipGuard lifeStageOwnershipGuard;
    private final TimelineDailySummaryService timelineSummaries;
    private final RecordCreationService creationService;
    private final DeletedRecordService deletedRecords;
    private final AccountWriteLock accountWriteLock;
    private final TrialRecordService trialRecords;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<StudyRecordVO> page(
        long pageNo,
        long pageSize,
        LocalDate from,
        LocalDate to,
        Long noteId,
        Long stageId,
        String keyword
    ) {
        RecordDates.validateRange(from, to);
        Long userId = CurrentUser.requireUserId();

        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        if (templateUserId != null) {
            String term = StringUtils.hasText(keyword) ? keyword.strip() : null;
            return pageTrialStudyRecords(
                userId, templateUserId, pageNo, pageSize, new TrialRecordFilter(from, to, stageId, noteId, term)
            );
        }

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
        return PageResponse.of(result, StudyRecordVO::from);
    }

    private PageResponse<StudyRecordVO> pageTrialStudyRecords(
        long userId,
        long templateUserId,
        long pageNo,
        long pageSize,
        TrialRecordFilter filter
    ) {
        var page = trialRecords.pageVisibleRecords(EntryType.STUDY, userId, templateUserId, pageNo, pageSize, filter);
        var records = trialRecords.loadPageRecords(page.getRecords(), studyRecordMapper);
        return PageResponse.of(page, reference -> StudyRecordVO.from(
            reference.visibleId(), records.get(reference.recordId()), reference.isOwnedBy(userId)
        ));
    }

    @Override
    @Transactional(readOnly = true)
    public StudyRecordVO getDetail(Long id) {
        long userId = CurrentUser.requireUserId();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.STUDY, userId, id, "学习记录不存在");
        StudyRecord record = requireOwnedStudyRecord(reference.ownerUserId(), reference.recordId());
        return StudyRecordVO.from(reference.visibleId(), record, reference.isOwnedBy(userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(StudyRecordSaveRequest request, String requestKey) {
        long userId = accountWriteLock.lockCurrentUser();
        var fields = JsonNodeFactory.instance.arrayNode();
        fields.add(request.title());
        fields.add(request.content());
        fields.add(request.understanding());
        fields.add(request.questions());
        fields.add(request.studyDate().toString());
        fields.add(request.stageId());
        fields.add(request.noteId());
        return creationService.createOrReplay(userId, RecordType.STUDY, requestKey, fields,
            () -> insertStudyRecord(userId, request));
    }

    private long insertStudyRecord(long userId, StudyRecordSaveRequest request) {
        // 关联归属校验：笔记 / 阶段（外键只保证存在，归属必须 Service 校验）
        String noteTitle = resolveOwnedNoteTitle(userId, request.noteId());
        lifeStageOwnershipGuard.verifyOwnedStageIfPresent(userId, request.stageId());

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
        long userId = accountWriteLock.lockCurrentUser();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.STUDY, userId, id, "学习记录不存在");
        StudyRecord record = requireOwnedStudyRecord(reference.ownerUserId(), reference.recordId());
        long nextVersion = RecordVersions.nextVersion(record.getVersion(), request.expectedVersion());
        String noteTitle = resolveOwnedNoteTitle(userId, request.noteId());
        lifeStageOwnershipGuard.verifyOwnedStageIfPresent(userId, request.stageId());

        if (!reference.isOwnedBy(userId)) {
            StudyRecord copy = new StudyRecord();
            copy.setUserId(userId);
            copy.setVersion(nextVersion);
            applyStudyRecordFields(copy, request, noteTitle);
            studyRecordMapper.insert(copy);
            trialRecords.insertPrivateCopy(EntryType.STUDY, userId, reference.visibleId(), copy.getId());
            timelineSummaries.refreshDate(userId, EntryType.STUDY, copy.getStudyDate());
            return;
        }

        // 关联了笔记才覆盖快照；解除关联时保留已有快照。
        LocalDate previousDate = record.getStudyDate();
        applyStudyRecordFields(record, request, noteTitle);
        record.setVersion(nextVersion);
        int updated = studyRecordMapper.update(record, Wrappers.<StudyRecord>lambdaUpdate()
            .eq(StudyRecord::getId, record.getId())
            .eq(StudyRecord::getUserId, userId)
            .eq(StudyRecord::getVersion, request.expectedVersion()));
        if (updated != 1) {
            throw RecordVersions.conflict();
        }
        timelineSummaries.refreshAfterDateChange(userId, EntryType.STUDY, previousDate, record.getStudyDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long expectedVersion) {
        long userId = accountWriteLock.lockCurrentUser();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.STUDY, userId, id, "学习记录不存在");
        StudyRecord record = requireOwnedStudyRecord(reference.ownerUserId(), reference.recordId());
        if (expectedVersion != null && !expectedVersion.equals(record.getVersion())) {
            throw RecordVersions.conflict();
        }
        trialRecords.hideTemplateRecordIfPresent(EntryType.STUDY, userId, reference);
        if (reference.isOwnedBy(userId)) {
            deletedRecords.archiveBeforeDelete(userId, DeletedRecordType.STUDY, record.getId());
            studyRecordMapper.deleteById(record.getId());
            timelineSummaries.refreshDate(userId, EntryType.STUDY, record.getStudyDate());
        }
    }

    /**
     * 校验学习记录存在且属于当前用户（跨用户 → 404）
     */
    private StudyRecord requireOwnedStudyRecord(long userId, Long id) {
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
                .select(KnowledgeNote::getTitle)
                .eq(KnowledgeNote::getId, noteId)
                .eq(KnowledgeNote::getUserId, userId)
        );
        if (note == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "知识笔记不存在");
        }
        return note.getTitle();
    }

    private void applyStudyRecordFields(
        StudyRecord record,
        StudyRecordSaveRequest request,
        String noteTitleSnapshot
    ) {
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
}
