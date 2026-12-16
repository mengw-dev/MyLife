package cn.mengw21.mylife.module.diary.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.trash.model.DeletedRecordType;
import cn.mengw21.mylife.module.trash.service.DeletedRecordService;
import cn.mengw21.mylife.module.diary.creation.DiaryCreationReceipt;
import cn.mengw21.mylife.module.diary.creation.DiaryCreationReceiptMapper;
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
import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations;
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
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DiaryServiceImpl implements DiaryService {

    private static final long DEFAULT_PAGE_SIZE = 20L;

    private final DiaryMapper diaryMapper;
    private final DiaryCreationReceiptMapper creationReceipts;
    private final DiaryMediaLinkMapper diaryMediaLinkMapper;
    private final LifeStageOwnershipGuard lifeStageOwnershipGuard;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final TimelineDailySummaryService timelineSummaries;
    private final DeletedRecordService deletedRecords;
    private final AccountWriteLock accountWriteLock;
    private final TrialRecordService trialRecords;
    private final CollegeLifeIllustrations illustrations;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DiaryVO> page(
        long pageNo,
        long pageSize,
        String keyword,
        LocalDate from,
        LocalDate to,
        Long stageId,
        boolean ownedOnly
    ) {
        RecordDates.validateRange(from, to);
        Long userId = CurrentUser.requireUserId();

        Long templateUserId = CurrentUser.getTrialTemplateUserId();
        if (templateUserId != null) {
            return pageTrialDiaries(
                userId, templateUserId, pageNo, pageSize, keyword, from, to, stageId, ownedOnly
            );
        }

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

        IPage<Diary> result = diaryMapper.selectPage(
            new Page<>(pageNo, pageSize == 0 ? DEFAULT_PAGE_SIZE : pageSize),
            query
        );
        // 先批量装配照片，再逐条转 VO（避免 N+1）
        Map<Long, List<Long>> mediaIdsByDiaryId = findMediaIdsByDiaryId(result.getRecords());
        return PageResponse.of(
            result,
            diary -> toDiaryVO(
                diary.getId(), diary, true, mediaIdsByDiaryId.getOrDefault(diary.getId(), List.of()), null
            )
        );
    }

    private PageResponse<DiaryVO> pageTrialDiaries(
        long userId,
        long templateUserId,
        long pageNo,
        long pageSize,
        String keyword,
        LocalDate from,
        LocalDate to,
        Long stageId,
        boolean ownedOnly
    ) {
        String term = StringUtils.hasText(keyword) ? keyword.strip() : null;
        var page = trialRecords.pageVisibleRecords(
            EntryType.DIARY, userId, templateUserId, pageNo, pageSize == 0 ? DEFAULT_PAGE_SIZE : pageSize,
            new TrialRecordFilter(from, to, stageId, null, term, ownedOnly)
        );
        var records = trialRecords.loadPageRecords(page.getRecords(), diaryMapper);
        var media = findMediaIdsByDiaryId(records.values().stream()
            .filter(diary -> diary.getUserId() == userId)
            .toList());
        return PageResponse.of(page, reference -> toDiaryVO(
            reference.visibleId(), records.get(reference.recordId()), reference.isOwnedBy(userId),
            media.getOrDefault(reference.recordId(), List.of()), null
        ));
    }

    @Override
    @Transactional(readOnly = true)
    public DiaryVO getDetail(Long id) {
        long userId = CurrentUser.requireUserId();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.DIARY, userId, id, "日记不存在");
        Diary diary = requireOwnedDiary(reference.ownerUserId(), reference.recordId());
        List<Long> mediaIds = reference.isOwnedBy(userId)
            ? findMediaIdsByDiaryId(List.of(diary)).getOrDefault(diary.getId(), List.of())
            : List.of();
        LocalDate illustrationId = reference.isOwnedBy(userId)
            ? diary.getTrialIllustrationDate() : findTemplateIllustration(diary);
        return toDiaryVO(reference.visibleId(), diary, reference.isOwnedBy(userId), mediaIds, illustrationId);
    }

    private LocalDate findTemplateIllustration(Diary template) {
        return illustrations.findForCurrentTrial()
            .map(catalog -> catalog.idForDiary(template.getRecordDate(), template.getTitle()))
            .orElse(null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(DiarySaveRequest request, String requestKey) {
        long userId = accountWriteLock.lockCurrentUser();
        String requestHash = null;
        if (requestKey != null) {
            requestHash = DiaryCreationReceipt.hashRequest(request);
            DiaryCreationReceipt receipt = creationReceipts.findReceipt(userId, requestKey);
            if (receipt != null) {
                if (!requestHash.equals(receipt.requestHash())) {
                    throw new BusinessException(ApiResponse.DIARY_CREATION_CONFLICT, "该创建标识已用于不同内容");
                }
                if (receipt.diaryId() == null) {
                    throw new BusinessException(ApiResponse.DIARY_CREATION_CONFLICT, "本次创建的日记已删除");
                }
                return receipt.diaryId();
            }
        }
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
        if (requestKey != null) {
            creationReceipts.insertReceipt(userId, requestKey, requestHash, diary.getId());
        }
        return diary.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, DiarySaveRequest request) {
        long userId = accountWriteLock.lockCurrentUser();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.DIARY, userId, id, "日记不存在");
        Diary diary = requireOwnedDiary(reference.ownerUserId(), reference.recordId());
        long nextVersion = requireNextDiaryVersion(diary, request.expectedVersion());
        lifeStageOwnershipGuard.verifyOwnedStageIfPresent(userId, request.stageId());
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds();
        mediaOwnershipGuard.lockOwnedMediaFiles(userId, mediaIds);

        if (!reference.isOwnedBy(userId)) {
            Diary copy = new Diary();
            copy.setUserId(userId);
            applyDiaryFields(copy, request);
            // 插图只从可见原稿继承，改标题或改期均不改变资源归属。
            if (!Boolean.TRUE.equals(request.removeIllustration())) {
                copy.setTrialIllustrationDate(findTemplateIllustration(diary));
            }
            // The borrowed ID remains visible after copy-on-write, so advance its visible version as well.
            copy.setVersion(nextVersion);
            diaryMapper.insert(copy);
            trialRecords.insertPrivateCopy(EntryType.DIARY, userId, reference.visibleId(), copy.getId());
            insertDiaryMediaLinks(copy.getId(), mediaIds);
            timelineSummaries.refreshDate(userId, EntryType.DIARY, copy.getRecordDate());
            return;
        }

        LocalDate previousDate = diary.getRecordDate();
        applyDiaryFields(diary, request);
        if (Boolean.TRUE.equals(request.removeIllustration())) {
            diary.setTrialIllustrationDate(null);
        }
        diary.setVersion(nextVersion);
        int updated = diaryMapper.update(diary, Wrappers.<Diary>lambdaUpdate()
            .eq(Diary::getId, diary.getId())
            .eq(Diary::getUserId, userId)
            .eq(Diary::getVersion, request.expectedVersion()));
        if (updated != 1) {
            throw diaryVersionConflict();
        }
        replaceDiaryMediaLinks(diary.getId(), mediaIds);
        timelineSummaries.refreshAfterDateChange(userId, EntryType.DIARY, previousDate, diary.getRecordDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id, Long expectedVersion) {
        long userId = accountWriteLock.lockCurrentUser();
        TrialRecordReference reference = trialRecords.requireRecord(EntryType.DIARY, userId, id, "日记不存在");
        Diary diary = requireOwnedDiary(reference.ownerUserId(), reference.recordId());
        if (expectedVersion != null && !expectedVersion.equals(diary.getVersion())) {
            throw diaryVersionConflict();
        }
        trialRecords.hideTemplateRecordIfPresent(EntryType.DIARY, userId, reference);
        if (reference.isOwnedBy(userId)) {
            // 关联表随外键级联删除；事件保留并解除 diary_id；被引用的照片不删除。
            deletedRecords.archiveBeforeDelete(userId, DeletedRecordType.DIARY, diary.getId());
            diaryMapper.deleteById(diary.getId());
            timelineSummaries.refreshDate(userId, EntryType.DIARY, diary.getRecordDate());
        }
    }

    private long requireNextDiaryVersion(Diary diary, Long expectedVersion) {
        if (expectedVersion == null) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请重新读取日记后再提交版本");
        }
        if (!expectedVersion.equals(diary.getVersion())) {
            throw diaryVersionConflict();
        }
        return Math.incrementExact(expectedVersion);
    }

    private BusinessException diaryVersionConflict() {
        return new BusinessException(ApiResponse.DIARY_VERSION_CONFLICT, "日记已更新，请先核对已保存版本");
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
        diary.setWeatherCode(request.weatherCode());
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
            Wrappers.<DiaryMediaLink>lambdaQuery()
                .in(DiaryMediaLink::getDiaryId, diaryIds)
                .orderByAsc(DiaryMediaLink::getId)
        );
        return links.stream()
            .collect(Collectors.groupingBy(
                DiaryMediaLink::getDiaryId,
                Collectors.mapping(DiaryMediaLink::getMediaId, Collectors.toList())
            ));
    }

    private DiaryVO toDiaryVO(
        Long visibleId,
        Diary diary,
        boolean ownRecord,
        List<Long> mediaIds,
        LocalDate illustrationId
    ) {
        return new DiaryVO(
            visibleId,
            diary.getTitle(),
            diary.getContent(),
            diary.getRecordDate(),
            diary.getWeatherCode(),
            ownRecord ? diary.getStageId() : null,
            mediaIds,
            illustrationId,
            diary.getVersion(),
            diary.getCreatedAt(),
            diary.getUpdatedAt()
        );
    }
}
