package cn.mengw21.mylife.module.diary.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.diary.dto.DiarySaveRequest;
import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.entity.DiaryMedia;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import cn.mengw21.mylife.module.diary.mapper.DiaryMediaMapper;
import cn.mengw21.mylife.module.diary.service.DiaryService;
import cn.mengw21.mylife.module.diary.vo.DiaryVO;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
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
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DiaryServiceImpl implements DiaryService {

    private static final long DEFAULT_PAGE_SIZE = 20L;

    private final DiaryMapper diaryMapper;
    private final DiaryMediaMapper diaryMediaMapper;
    private final LifeStageMapper lifeStageMapper;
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
        Map<Long, List<Long>> mediaMap = findMediaIdsByDiaryId(result.getRecords());
        return PageResponse.of(result, diary -> toVO(diary, mediaMap));
    }

    @Override
    public DiaryVO getDetail(Long id) {
        Diary diary = requireOwnedDiary(id);
        Map<Long, List<Long>> mediaMap = findMediaIdsByDiaryId(List.of(diary));
        return toVO(diary, mediaMap);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(DiarySaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        requireOwnedStage(userId, request.stageId());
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
        accountWriteLock.lockCurrentUser();
        Diary diary = requireOwnedDiary(id);
        LocalDate previousDate = diary.getRecordDate();
        requireOwnedStage(diary.getUserId(), request.stageId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(diary.getUserId(), mediaIds);

        applyDiaryFields(diary, request);
        diaryMapper.updateById(diary);

        diaryMediaMapper.delete(Wrappers.<DiaryMedia>lambdaQuery().eq(DiaryMedia::getDiaryId, id));
        insertDiaryMediaLinks(id, mediaIds);
        timelineSummaries.refreshAfterDateChange(diary.getUserId(), EntryType.DIARY, previousDate, diary.getRecordDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        accountWriteLock.lockCurrentUser();
        Diary diary = requireOwnedDiary(id);
        // 关联表随外键级联删除；事件保留并解除 diary_id；被引用的照片不删除
        diaryMapper.deleteById(diary.getId());
        timelineSummaries.refreshDate(diary.getUserId(), EntryType.DIARY, diary.getRecordDate());
    }

    /**
     * 校验日记存在且属于当前用户（跨用户 → 404，不暴露资源存在性）
     */
    private Diary requireOwnedDiary(Long id) {
        Long userId = CurrentUser.requireUserId();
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

    /**
     * 关联阶段归属校验：外键只保证 ID 存在，归属必须由 Service 校验
     */
    private void requireOwnedStage(Long userId, Long stageId) {
        if (stageId == null) {
            return;
        }
        Long count = lifeStageMapper.selectCount(
            Wrappers.<LifeStage>lambdaQuery()
                .eq(LifeStage::getId, stageId)
                .eq(LifeStage::getUserId, userId)
        );
        if (count == 0) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "阶段不存在");
        }
    }

    private void applyDiaryFields(Diary diary, DiarySaveRequest request) {
        diary.setTitle(request.title());
        diary.setContent(request.content());
        diary.setRecordDate(request.recordDate());
        diary.setStageId(request.stageId());
    }

    /**
     * 保存照片关联（mediaIds 去重后插入）
     */
    private void insertDiaryMediaLinks(Long diaryId, List<Long> mediaIds) {
        mediaIds.stream().filter(id -> id != null).distinct().forEach(mediaId -> {
            DiaryMedia link = new DiaryMedia();
            link.setDiaryId(diaryId);
            link.setMediaId(mediaId);
            diaryMediaMapper.insert(link);
        });
    }

    /**
     * 批量装配：diaryId → 照片 ID 列表（一次批量查询，避免 N+1）
     */
    private Map<Long, List<Long>> findMediaIdsByDiaryId(List<Diary> diaries) {
        List<Long> diaryIds = diaries.stream().map(Diary::getId).toList();
        if (diaryIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return diaryMediaMapper.selectList(
                Wrappers.<DiaryMedia>lambdaQuery().in(DiaryMedia::getDiaryId, diaryIds))
            .stream()
            .collect(Collectors.groupingBy(
                DiaryMedia::getDiaryId,
                Collectors.mapping(DiaryMedia::getMediaId, Collectors.toList())
            ));
    }

    private DiaryVO toVO(Diary diary, Map<Long, List<Long>> mediaMap) {
        return new DiaryVO(
            diary.getId(),
            diary.getTitle(),
            diary.getContent(),
            diary.getRecordDate(),
            diary.getStageId(),
            mediaMap.getOrDefault(diary.getId(), List.of()),
            diary.getCreatedAt(),
            diary.getUpdatedAt()
        );
    }
}
