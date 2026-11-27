package cn.mengw21.mylife.module.knowledge.note.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.knowledge.category.entity.KnowledgeCategory;
import cn.mengw21.mylife.module.knowledge.category.mapper.KnowledgeCategoryMapper;
import cn.mengw21.mylife.module.knowledge.note.dto.KnowledgeNoteSaveRequest;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNote;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNoteMedia;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMapper;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMediaMapper;
import cn.mengw21.mylife.module.knowledge.note.service.KnowledgeNoteService;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteVO;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.study.entity.StudyRecord;
import cn.mengw21.mylife.module.study.mapper.StudyRecordMapper;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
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
    private final KnowledgeNoteMediaMapper noteMediaMapper;
    private final KnowledgeCategoryMapper categoryMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final AccountWriteLock accountWriteLock;

    @Override
    public PageResponse<KnowledgeNoteVO> page(long pageNo, long pageSize, String keyword, Long categoryId) {
        Long userId = CurrentUser.requireUserId();

        var query = Wrappers.<KnowledgeNote>lambdaQuery().eq(KnowledgeNote::getUserId, userId);
        if (StringUtils.hasText(keyword)) {
            String term = keyword.strip();
            query.and(w -> w.apply("LOCATE({0}, title) > 0", term)
                .or().apply("LOCATE({0}, content_markdown) > 0", term));
        }
        if (categoryId != null) {
            query.eq(KnowledgeNote::getCategoryId, categoryId);
        }
        // 对齐索引 (user_id, category_id, updated_at, id)
        query.orderByDesc(KnowledgeNote::getUpdatedAt).orderByDesc(KnowledgeNote::getId);

        IPage<KnowledgeNote> result = noteMapper.selectPage(new Page<>(pageNo, pageSize), query);
        Map<Long, List<Long>> mediaMap = findMediaIdsByNoteId(result.getRecords());
        return PageResponse.of(result, note -> toVO(note, mediaMap));
    }

    @Override
    public KnowledgeNoteVO getDetail(Long id) {
        KnowledgeNote note = requireOwnedNote(id);
        return toVO(note, findMediaIdsByNoteId(List.of(note)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(KnowledgeNoteSaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        requireOwnedCategory(userId, request.categoryId());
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
        KnowledgeNote note = requireOwnedNote(id);
        requireOwnedCategory(userId, request.categoryId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(note.getUserId(), mediaIds);

        applyNoteFields(note, request);
        noteMapper.updateById(note);

        noteMediaMapper.delete(Wrappers.<KnowledgeNoteMedia>lambdaQuery().eq(KnowledgeNoteMedia::getNoteId, id));
        insertNoteMediaLinks(id, mediaIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        accountWriteLock.lockCurrentUser();
        KnowledgeNote note = requireOwnedNote(id);
        // 外键将学习记录的 note_id 置空，标题快照保留。
        noteMapper.deleteById(note.getId());
    }

    @Override
    public List<StudyRecordVO> listStudyRecords(Long id) {
        KnowledgeNote note = requireOwnedNote(id);
        List<StudyRecord> records = studyRecordMapper.selectList(
            Wrappers.<StudyRecord>lambdaQuery()
                .eq(StudyRecord::getUserId, note.getUserId())
                .eq(StudyRecord::getNoteId, id)
                .orderByDesc(StudyRecord::getStudyDate)
                .orderByDesc(StudyRecord::getId)
        );
        return records.stream()
            .map(record -> new StudyRecordVO(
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
            ))
            .toList();
    }

    /**
     * 校验笔记存在且属于当前用户（跨用户 → 404）
     */
    private KnowledgeNote requireOwnedNote(Long id) {
        Long userId = CurrentUser.requireUserId();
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
    private void requireOwnedCategory(Long userId, Long categoryId) {
        boolean exists = categoryMapper.exists(
            Wrappers.<KnowledgeCategory>lambdaQuery()
                .eq(KnowledgeCategory::getId, categoryId)
                .eq(KnowledgeCategory::getUserId, userId)
        );
        if (!exists) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "分类不存在");
        }
    }

    private void applyNoteFields(KnowledgeNote note, KnowledgeNoteSaveRequest request) {
        note.setTitle(request.title());
        note.setContentMarkdown(request.contentMarkdown());
        note.setCategoryId(request.categoryId());
    }

    private void insertNoteMediaLinks(Long noteId, List<Long> mediaIds) {
        mediaIds.stream().filter(id -> id != null).distinct().forEach(mediaId -> {
            KnowledgeNoteMedia link = new KnowledgeNoteMedia();
            link.setNoteId(noteId);
            link.setMediaId(mediaId);
            noteMediaMapper.insert(link);
        });
    }

    /**
     * 批量装配：noteId → 照片 ID 列表
     */
    private Map<Long, List<Long>> findMediaIdsByNoteId(List<KnowledgeNote> notes) {
        List<Long> noteIds = notes.stream().map(KnowledgeNote::getId).toList();
        if (noteIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return noteMediaMapper.selectList(
                Wrappers.<KnowledgeNoteMedia>lambdaQuery().in(KnowledgeNoteMedia::getNoteId, noteIds))
            .stream()
            .collect(Collectors.groupingBy(
                KnowledgeNoteMedia::getNoteId,
                Collectors.mapping(KnowledgeNoteMedia::getMediaId, Collectors.toList())
            ));
    }

    private KnowledgeNoteVO toVO(KnowledgeNote note, Map<Long, List<Long>> mediaMap) {
        return new KnowledgeNoteVO(
            note.getId(),
            note.getTitle(),
            note.getContentMarkdown(),
            note.getCategoryId(),
            mediaMap.getOrDefault(note.getId(), List.of()),
            note.getCreatedAt(),
            note.getUpdatedAt()
        );
    }
}
