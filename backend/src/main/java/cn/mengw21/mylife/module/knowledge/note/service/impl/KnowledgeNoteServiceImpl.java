package cn.mengw21.mylife.module.knowledge.note.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.trash.model.DeletedRecordType;
import cn.mengw21.mylife.module.trash.service.DeletedRecordService;
import cn.mengw21.mylife.module.knowledge.category.entity.KnowledgeCategory;
import cn.mengw21.mylife.module.knowledge.category.mapper.KnowledgeCategoryMapper;
import cn.mengw21.mylife.module.knowledge.note.dto.KnowledgeNoteSaveRequest;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNote;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNoteMediaLink;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMapper;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMediaLinkMapper;
import cn.mengw21.mylife.module.knowledge.note.service.KnowledgeNoteService;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteOptionVO;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteVO;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.study.entity.StudyRecord;
import cn.mengw21.mylife.module.study.mapper.StudyRecordMapper;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;
import cn.mengw21.mylife.module.timeline.enums.EntryType;
import cn.mengw21.mylife.module.trial.service.record.TrialRecordService;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 知识笔记服务实现
 */
@Service
@RequiredArgsConstructor
public class KnowledgeNoteServiceImpl implements KnowledgeNoteService {

    private final KnowledgeNoteMapper noteMapper;
    private final KnowledgeNoteMediaLinkMapper noteMediaLinkMapper;
    private final KnowledgeCategoryMapper categoryMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final TrialRecordService trialRecords;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final DeletedRecordService deletedRecords;
    private final AccountWriteLock accountWriteLock;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<KnowledgeNoteVO> page(long pageNo, long pageSize, String keyword, Long categoryId) {
        var query = ownedNotesMatching(keyword);
        if (categoryId != null) {
            query.eq(KnowledgeNote::getCategoryId, categoryId);
        }
        return readNotePage(pageNo, pageSize, query);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<KnowledgeNoteOptionVO> pageOptions(long page, long pageSize, String keyword, Long id) {
        var query = ownedNotesMatching(keyword)
            .select(KnowledgeNote::getId, KnowledgeNote::getTitle, KnowledgeNote::getCreatedAt)
            .eq(id != null, KnowledgeNote::getId, id);
        IPage<KnowledgeNote> result = noteMapper.selectPage(new Page<>(page, pageSize), query);
        return PageResponse.of(result, note -> new KnowledgeNoteOptionVO(
            note.getId(), note.getTitle(), note.getCreatedAt()
        ));
    }

    private LambdaQueryWrapper<KnowledgeNote> ownedNotesMatching(String keyword) {
        var query = Wrappers.<KnowledgeNote>lambdaQuery()
            .eq(KnowledgeNote::getUserId, CurrentUser.requireUserId());
        if (StringUtils.hasText(keyword)) {
            String term = keyword.strip();
            query.and(w -> w.apply("LOCATE({0}, title) > 0", term)
                .or().apply("LOCATE({0}, content_markdown) > 0", term));
        }
        return query.orderByDesc(KnowledgeNote::getUpdatedAt).orderByDesc(KnowledgeNote::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<KnowledgeNoteVO> pageForExport(
        long pageNo,
        long pageSize,
        LocalDate from,
        LocalDate to,
        List<Long> categoryIds
    ) {
        var query = Wrappers.<KnowledgeNote>lambdaQuery()
            .eq(KnowledgeNote::getUserId, CurrentUser.requireUserId());
        if (!categoryIds.isEmpty()) {
            query.in(KnowledgeNote::getCategoryId, categoryIds);
        }
        // created_at is UTC. Match the UTC+08:00 day used by the timeline search.
        if (from != null && from.isAfter(LocalDate.of(1000, 1, 1))) {
            query.ge(KnowledgeNote::getCreatedAt, from.atStartOfDay().minusHours(8));
        }
        // The maximum supported date ends the MySQL DATETIME range.
        if (to != null && !to.equals(LocalDate.of(9999, 12, 31))) {
            query.lt(KnowledgeNote::getCreatedAt, to.plusDays(1).atStartOfDay().minusHours(8));
        }
        query.orderByDesc(KnowledgeNote::getCreatedAt).orderByDesc(KnowledgeNote::getId);
        return readNotePage(pageNo, pageSize, query);
    }

    private PageResponse<KnowledgeNoteVO> readNotePage(
        long pageNo,
        long pageSize,
        LambdaQueryWrapper<KnowledgeNote> query
    ) {
        IPage<KnowledgeNote> result = noteMapper.selectPage(new Page<>(pageNo, pageSize), query);
        Map<Long, List<Long>> mediaIdsByNoteId = findMediaIdsByNoteId(result.getRecords());
        return PageResponse.of(
            result,
            note -> toNoteVO(note, mediaIdsByNoteId.getOrDefault(note.getId(), List.of()))
        );
    }

    @Override
    @Transactional(readOnly = true)
    public KnowledgeNoteVO getDetail(Long id) {
        KnowledgeNote note = requireOwnedNote(CurrentUser.requireUserId(), id);
        List<Long> mediaIds = findMediaIdsByNoteId(List.of(note)).getOrDefault(id, List.of());
        return toNoteVO(note, mediaIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(KnowledgeNoteSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        verifyOwnedCategory(userId, request.categoryId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        KnowledgeNote note = new KnowledgeNote();
        note.setUserId(userId);
        applyNoteFields(note, request);
        noteMapper.insert(note);

        insertNoteMediaLinks(note.getId(), mediaIds);
        return note.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, KnowledgeNoteSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        KnowledgeNote note = requireOwnedNote(userId, id);
        Long expectedVersion = request.expectedVersion();
        if (expectedVersion == null) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请重新读取笔记后再提交版本");
        }
        if (!expectedVersion.equals(note.getVersion())) {
            throw noteVersionConflict();
        }
        verifyOwnedCategory(userId, request.categoryId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        applyNoteFields(note, request);
        note.setVersion(Math.incrementExact(expectedVersion));
        int updated = noteMapper.update(note, Wrappers.<KnowledgeNote>lambdaUpdate()
            .eq(KnowledgeNote::getId, id)
            .eq(KnowledgeNote::getUserId, userId)
            .eq(KnowledgeNote::getVersion, expectedVersion));
        if (updated != 1) {
            throw noteVersionConflict();
        }

        replaceNoteMediaLinks(id, mediaIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long expectedVersion) {
        long userId = accountWriteLock.lockCurrentUser();
        KnowledgeNote note = requireOwnedNote(userId, id);
        if (expectedVersion != null && !expectedVersion.equals(note.getVersion())) {
            throw noteVersionConflict();
        }
        // 外键将学习记录的 note_id 置空，标题快照保留。
        deletedRecords.archiveBeforeDelete(userId, DeletedRecordType.NOTE, note.getId());
        noteMapper.deleteById(note.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudyRecordVO> listStudyRecords(Long id, long page, long pageSize) {
        long userId = CurrentUser.requireUserId();
        if (!noteMapper.exists(Wrappers.<KnowledgeNote>lambdaQuery()
            .eq(KnowledgeNote::getUserId, userId).eq(KnowledgeNote::getId, id))) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "知识笔记不存在");
        }
        List<StudyRecord> records = studyRecordMapper.selectPage(
            new Page<StudyRecord>(page, pageSize, false),
            Wrappers.<StudyRecord>lambdaQuery()
                .eq(StudyRecord::getUserId, userId)
                .eq(StudyRecord::getNoteId, id)
                .orderByDesc(StudyRecord::getStudyDate)
                .orderByDesc(StudyRecord::getId)
        ).getRecords();
        var visibleIds = trialRecords.findVisibleIds(
            EntryType.STUDY, userId, records.stream().map(StudyRecord::getId).toList()
        );
        return records.stream()
            .map(record -> StudyRecordVO.from(
                visibleIds.getOrDefault(record.getId(), record.getId()), record, true
            ))
            .toList();
    }

    /**
     * 校验笔记存在且属于当前用户（跨用户 → 404）
     */
    private KnowledgeNote requireOwnedNote(long userId, Long id) {
        KnowledgeNote note = noteMapper.selectOne(
            Wrappers.<KnowledgeNote>lambdaQuery()
                .eq(KnowledgeNote::getId, id)
                .eq(KnowledgeNote::getUserId, userId)
        );
        if (note == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "知识笔记不存在");
        }
        return note;
    }

    /**
     * 分类归属校验（外键只保证 ID 存在）
     */
    private void verifyOwnedCategory(Long userId, Long categoryId) {
        boolean exists = categoryMapper.exists(
            Wrappers.<KnowledgeCategory>lambdaQuery()
                .eq(KnowledgeCategory::getId, categoryId)
                .eq(KnowledgeCategory::getUserId, userId)
        );
        if (!exists) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "分类不存在");
        }
    }

    private BusinessException noteVersionConflict() {
        return new BusinessException(ApiResponse.NOTE_VERSION_CONFLICT, "笔记已更新，请先核对已保存版本");
    }

    private void applyNoteFields(KnowledgeNote note, KnowledgeNoteSaveRequest request) {
        note.setTitle(request.title());
        note.setContentMarkdown(request.contentMarkdown());
        note.setCategoryId(request.categoryId());
    }

    private void replaceNoteMediaLinks(Long noteId, List<Long> mediaIds) {
        noteMediaLinkMapper.delete(
            Wrappers.<KnowledgeNoteMediaLink>lambdaQuery().eq(KnowledgeNoteMediaLink::getNoteId, noteId)
        );
        insertNoteMediaLinks(noteId, mediaIds);
    }

    private void insertNoteMediaLinks(Long noteId, List<Long> mediaIds) {
        for (Long mediaId : mediaIds.stream().distinct().toList()) {
            KnowledgeNoteMediaLink link = new KnowledgeNoteMediaLink();
            link.setNoteId(noteId);
            link.setMediaId(mediaId);
            noteMediaLinkMapper.insert(link);
        }
    }

    /**
     * 批量装配：noteId → 照片 ID 列表
     */
    private Map<Long, List<Long>> findMediaIdsByNoteId(List<KnowledgeNote> notes) {
        List<Long> noteIds = notes.stream().map(KnowledgeNote::getId).toList();
        if (noteIds.isEmpty()) {
            return Map.of();
        }
        List<KnowledgeNoteMediaLink> links = noteMediaLinkMapper.selectList(
            Wrappers.<KnowledgeNoteMediaLink>lambdaQuery()
                .in(KnowledgeNoteMediaLink::getNoteId, noteIds)
                .orderByAsc(KnowledgeNoteMediaLink::getId)
        );
        return links.stream()
            .collect(Collectors.groupingBy(
                KnowledgeNoteMediaLink::getNoteId,
                Collectors.mapping(KnowledgeNoteMediaLink::getMediaId, Collectors.toList())
            ));
    }

    private KnowledgeNoteVO toNoteVO(KnowledgeNote note, List<Long> mediaIds) {
        return new KnowledgeNoteVO(
            note.getId(),
            note.getTitle(),
            note.getContentMarkdown(),
            note.getCategoryId(),
            mediaIds,
            note.getVersion(),
            note.getCreatedAt(),
            note.getUpdatedAt()
        );
    }
}
