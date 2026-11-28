package cn.mengw21.mylife.module.diary.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.diary.dto.DiarySaveRequest;
import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.entity.DiaryMediaLink;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import cn.mengw21.mylife.module.diary.mapper.DiaryMediaLinkMapper;
import cn.mengw21.mylife.module.diary.service.DiaryService;
import cn.mengw21.mylife.module.diary.vo.DiaryVO;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.stage.service.LifeStageOwnershipGuard;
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
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DiaryServiceImpl implements DiaryService {

    private static final long DEFAULT_PAGE_SIZE = 20L;

    private final DiaryMapper diaryMapper;
    private final DiaryMediaLinkMapper diaryMediaLinkMapper;
    private final LifeStageOwnershipGuard lifeStageOwnershipGuard;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final TimelineDailySummaryService timelineSummaries;
    private final AccountWriteLock accountWriteLock;

    @Override
    public PageResponse<DiaryVO> page(long pageNo, long pageSize, String keyword, LocalDate from,
                                      LocalDate to, Long stageId) {
        RecordDates.validateRange(from, to);
        Long userId = CurrentUser.requireUserId();

        var query = Wrappers.<Diary>lambdaQuery().eq(Diary::getUserId, userId);
        if (StringUtils.hasText(keyword)) {
            String term = keyword.strip();
            query.and(w -> w.apply("LOCATE({0}, title) > 0", term)
                .or().apply("LOCATE({0}, content) > 0", term));
        }
        if (from != null) {
            query.ge(Diary::getRecordDate, from);
        }
        if (to != null) {
            query.le(Diary::getRecordDate, to);
        }
        if (stageId != null) {
            query.eq(Diary::getStageId, stageId);
        }
        query.orderByDesc(Diary::getRecordDate).orderByDesc(Diary::getId);

        IPage<Diary> result = diaryMapper.selectPage(new Page<>(pageNo, pageSize == 0 ? DEFAULT_PAGE_SIZE : pageSize), query);
        // 先批量装配照片，再逐条转 VO（避免 N+1）
        Map<Long, List<Long>> mediaIdsByDiaryId = findMediaIdsByDiaryId(result.getRecords());
        return PageResponse.of(
            result,
            diary -> toDiaryVO(diary, mediaIdsByDiaryId.getOrDefault(diary.getId(), List.of()))
        );
    }

    @Override
    public DiaryVO getDetail(Long id) {
        Diary diary = requireOwnedDiary(CurrentUser.requireUserId(), id);
        List<Long> mediaIds = findMediaIdsByDiaryId(List.of(diary)).getOrDefault(id, List.of());
        return toDiaryVO(diary, mediaIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(DiarySaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        lifeStageOwnershipGuard.verifyOwnedStageIfPresent(userId, request.stageId());
        // 照片归属校验（他人照片 / 不存在 → 404）
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        Diary diary = new Diary();
        diary.setUserId(userId);
        applyDiaryFields(diary, request);
        diaryMapper.insert(diary);

        insertDiaryMediaLinks(diary.getId(), mediaIds);
        timelineSummaries.refreshDate(userId, EntryType.DIARY, diary.getRecordDate());
        return diary.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, DiarySaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        Diary diary = requireOwnedDiary(userId, id);
        LocalDate previousDate = diary.getRecordDate();
        lifeStageOwnershipGuard.verifyOwnedStageIfPresent(userId, request.stageId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        applyDiaryFields(diary, request);
        diaryMapper.updateById(diary);

        replaceDiaryMediaLinks(id, mediaIds);
        timelineSummaries.refreshAfterDateChange(userId, EntryType.DIARY, previousDate, diary.getRecordDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        long userId = accountWriteLock.lockCurrentUser();
        Diary diary = requireOwnedDiary(userId, id);
        // 关联表随外键级联删除；事件保留并解除 diary_id；被引用的照片不删除
        diaryMapper.deleteById(diary.getId());
        timelineSummaries.refreshDate(userId, EntryType.DIARY, diary.getRecordDate());
    }

    /**
     * 校验日记存在且属于当前用户（跨用户 → 404，不暴露资源存在性）
     */
    private Diary requireOwnedDiary(long userId, Long id) {
        Diary diary = diaryMapper.selectOne(
            Wrappers.<Diary>lambdaQuery()
                .eq(Diary::getId, id)
                .eq(Diary::getUserId, userId)
        );
        if (diary == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "日记不存在");
        }
        return diary;
    }

    private void applyDiaryFields(Diary diary, DiarySaveRequest request) {
        diary.setTitle(request.title());
        diary.setContent(request.content());
        diary.setRecordDate(request.recordDate());
        diary.setStageId(request.stageId());
    }

    private void replaceDiaryMediaLinks(Long diaryId, List<Long> mediaIds) {
        diaryMediaLinkMapper.delete(
            Wrappers.<DiaryMediaLink>lambdaQuery().eq(DiaryMediaLink::getDiaryId, diaryId)
        );
        insertDiaryMediaLinks(diaryId, mediaIds);
    }

    private void insertDiaryMediaLinks(Long diaryId, List<Long> mediaIds) {
        for (Long mediaId : mediaIds.stream().distinct().toList()) {
            DiaryMediaLink link = new DiaryMediaLink();
            link.setDiaryId(diaryId);
            link.setMediaId(mediaId);
            diaryMediaLinkMapper.insert(link);
        }
    }

    /**
     * 批量装配：diaryId → 照片 ID 列表（一次批量查询，避免 N+1）
     */
    private Map<Long, List<Long>> findMediaIdsByDiaryId(List<Diary> diaries) {
        List<Long> diaryIds = diaries.stream().map(Diary::getId).toList();
        if (diaryIds.isEmpty()) {
            return Map.of();
        }
        List<DiaryMediaLink> links = diaryMediaLinkMapper.selectList(
            Wrappers.<DiaryMediaLink>lambdaQuery().in(DiaryMediaLink::getDiaryId, diaryIds)
        );
        return links.stream()
            .collect(Collectors.groupingBy(
                DiaryMediaLink::getDiaryId,
                Collectors.mapping(DiaryMediaLink::getMediaId, Collectors.toList())
            ));
    }

    private DiaryVO toDiaryVO(Diary diary, List<Long> mediaIds) {
        return new DiaryVO(
            diary.getId(),
            diary.getTitle(),
            diary.getContent(),
            diary.getRecordDate(),
            diary.getStageId(),
            mediaIds,
            diary.getCreatedAt(),
            diary.getUpdatedAt()
        );
    }
}
