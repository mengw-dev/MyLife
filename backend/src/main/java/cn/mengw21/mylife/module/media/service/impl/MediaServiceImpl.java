package cn.mengw21.mylife.module.media.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.diary.entity.DiaryMediaLink;
import cn.mengw21.mylife.module.diary.mapper.DiaryMediaLinkMapper;
import cn.mengw21.mylife.module.event.entity.EventMediaLink;
import cn.mengw21.mylife.module.event.mapper.EventMediaLinkMapper;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNoteMediaLink;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMediaLinkMapper;
import cn.mengw21.mylife.module.media.dto.MediaMetadataUpdateRequest;
import cn.mengw21.mylife.module.media.entity.MediaFile;
import cn.mengw21.mylife.module.media.mapper.MediaFileMapper;
import cn.mengw21.mylife.module.media.mapper.TrialMediaOverrideMapper;
import cn.mengw21.mylife.module.media.service.MediaContent;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.media.service.MediaService;
import cn.mengw21.mylife.module.media.service.MediaStorageService;
import cn.mengw21.mylife.module.media.service.thumbnail.MediaThumbnailRenderer;
import cn.mengw21.mylife.module.media.service.thumbnail.ThumbnailSize;
import cn.mengw21.mylife.module.media.service.upload.MediaUploadValidator;
import cn.mengw21.mylife.module.media.service.upload.ValidatedMediaUpload;
import cn.mengw21.mylife.module.media.vo.MediaVO;
import cn.mengw21.mylife.module.monthprofile.mapper.MonthProfileMapper;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.entity.LifeStageMediaLink;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMediaLinkMapper;
import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations;
import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import cn.mengw21.mylife.module.yearprofile.mapper.YearProfileMapper;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    private final MediaFileMapper mediaFileMapper;
    private final TrialMediaOverrideMapper trialMediaOverrideMapper;
    private final CollegeLifeIllustrations collegeLifeIllustrations;
    private final MediaUploadValidator mediaUploadValidator;
    private final MediaThumbnailRenderer mediaThumbnailRenderer;
    private final MediaStorageService mediaStorageService;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final AccountWriteLock accountWriteLock;
    private final DiaryMediaLinkMapper diaryMediaLinkMapper;
    private final LifeStageMediaLinkMapper lifeStageMediaLinkMapper;
    private final KnowledgeNoteMediaLinkMapper knowledgeNoteMediaLinkMapper;
    private final EventMediaLinkMapper eventMediaLinkMapper;
    private final LifeStageMapper lifeStageMapper;
    private final YearProfileMapper yearProfileMapper;
    private final MonthProfileMapper monthProfileMapper;

    @Value("${mylife.media-quota-bytes:268435456}")
    private long mediaQuotaBytes;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaVO upload(MultipartFile file, String description, LocalDate takenDate) {
        RecordDates.validateRange(takenDate, null);
        ValidatedMediaUpload upload = mediaUploadValidator.validateUpload(file, description);
        byte[] bytes = upload.bytes();

        long userId = accountWriteLock.lockCurrentUser();
        requireAvailableSpace(userId, bytes.length);
        String storageKey = mediaStorageService.storeUpload(bytes, userId, upload.extension());

        MediaFile media = new MediaFile();
        media.setUserId(userId);
        media.setStorageKey(storageKey);
        media.setOriginalName(upload.originalName());
        media.setMimeType(upload.mimeType());
        media.setDescription(upload.description());
        media.setTakenDate(takenDate);
        media.setWidth(upload.width());
        media.setHeight(upload.height());
        media.setSizeBytes((long) bytes.length);
        media.setSha256(MediaFile.sha256(bytes));
        mediaFileMapper.insert(media);

        return MediaVO.from(media);
    }

    @Override
    public void requireAvailableSpace(long additionalBytes) {
        requireAvailableSpace(CurrentUser.requireUserId(), additionalBytes);
    }

    private void requireAvailableSpace(long userId, long additionalBytes) {
        if (additionalBytes < 0 || (additionalBytes > 0
            && mediaFileMapper.sumOwnedMediaBytes(userId) > mediaQuotaBytes - additionalBytes)) {
            throw new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE, "照片存储空间不足");
        }
    }

    @Override
    public PageResponse<MediaVO> page(long pageNo, long pageSize, String keyword, boolean ownedOnly) {
        long userId = CurrentUser.requireUserId();
        String term = keyword == null ? "" : keyword.strip();
        Long templateUserId = ownedOnly ? null : findTrialAlbumTemplateId();
        if (templateUserId != null) {
            Page<MediaFile> page = new Page<>(pageNo, pageSize);
            page.setOptimizeJoinOfCountSql(false);
            return PageResponse.of(mediaFileMapper.selectTrialAlbumPage(page, userId, templateUserId, term), MediaVO::from);
        }
        LambdaQueryWrapper<MediaFile> query = Wrappers.<MediaFile>lambdaQuery()
            .eq(MediaFile::getUserId, userId);
        if (!term.isEmpty()) {
            query.and(wrapper -> wrapper
                .apply("LOCATE({0}, original_name) > 0", term)
                .or()
                .apply("LOCATE({0}, description) > 0", term));
        }
        query.orderByDesc(MediaFile::getCreatedAt).orderByDesc(MediaFile::getId);
        IPage<MediaFile> result = mediaFileMapper.selectPage(new Page<>(pageNo, pageSize), query);
        return PageResponse.of(result, MediaVO::from);
    }

    @Override
    public MediaVO getDetail(Long id) {
        return MediaVO.from(requireVisibleMediaFile(CurrentUser.requireUserId(), id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaVO updateMetadata(Long id, MediaMetadataUpdateRequest request) {
        LocalDate takenDate = request.getTakenDate();
        RecordDates.validateRange(takenDate, null);
        long userId = accountWriteLock.lockCurrentUser();
        MediaFile media = requireVisibleMediaFile(userId, id);
        var expected = request.getExpected();
        if (expected != null && (!Objects.equals(expected.description(), media.getDescription())
            || !Objects.equals(expected.takenDate(), media.getTakenDate()))) {
            throw new BusinessException(ApiResponse.CONFLICT, "照片资料已更改，请重新打开后核对");
        }
        String description = request.getDescription();
        String normalizedDescription = description == null || description.isBlank() ? null : description.strip();
        if (media.getUserId() != userId) {
            trialMediaOverrideMapper.saveTrialMediaMetadata(
                userId, id, normalizedDescription, takenDate, request.isTakenDateSpecified()
            );
        } else {
            mediaFileMapper.update(null, Wrappers.<MediaFile>lambdaUpdate()
                .eq(MediaFile::getUserId, userId)
                .eq(MediaFile::getId, id)
                .set(MediaFile::getDescription, normalizedDescription)
                .set(request.isTakenDateSpecified(), MediaFile::getTakenDate, takenDate));
        }
        if (request.isTakenDateSpecified()) {
            media.setTakenDate(takenDate);
        }
        media.setDescription(normalizedDescription);
        return MediaVO.from(media);
    }

    @Override
    public MediaContent getContent(Long id) {
        MediaFile media = requireVisibleMediaFile(CurrentUser.requireUserId(), id);
        return resolveOriginalContent(media);
    }

    @Override
    public MediaContent getThumbnail(Long id, ThumbnailSize size) {
        MediaFile media = requireVisibleMediaFile(CurrentUser.requireUserId(), id);
        return mediaThumbnailRenderer.renderPhoto(media, size, () -> resolveOriginalContent(media));
    }

    private MediaContent resolveOriginalContent(MediaFile media) {
        if (media.getTemplateIllustrationDate() != null) {
            return new MediaContent(
                collegeLifeIllustrations.requirePackagedContent(media.getTemplateIllustrationDate()),
                media.getMimeType(),
                media.getOriginalName(),
                media.getSha256()
            );
        }
        return new MediaContent(
            mediaStorageService.open(media.getStorageKey()),
            media.getMimeType(),
            media.getOriginalName(),
            media.getSha256()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        long userId = accountWriteLock.lockCurrentUser();
        MediaFile media = requireVisibleMediaFile(userId, id);
        if (media.getUserId() != userId) {
            trialMediaOverrideMapper.hideTrialMedia(userId, id);
            return;
        }
        if (media.getTemplateIllustrationDate() != null) {
            throw new BusinessException(ApiResponse.CONFLICT, "内置模板照片随应用发布，无法删除");
        }

        mediaOwnershipGuard.lockOwnedMediaFileIfPresent(userId, id);
        requireMediaUnreferenced(id);

        mediaFileMapper.deleteById(media.getId());
        mediaStorageService.deleteAfterCommit(media.getStorageKey());
    }

    private void requireMediaUnreferenced(Long mediaId) {
        long referenceCount = diaryMediaLinkMapper.selectCount(
            Wrappers.<DiaryMediaLink>lambdaQuery().eq(DiaryMediaLink::getMediaId, mediaId)
        ) + lifeStageMediaLinkMapper.selectCount(
            Wrappers.<LifeStageMediaLink>lambdaQuery().eq(LifeStageMediaLink::getMediaId, mediaId)
        ) + knowledgeNoteMediaLinkMapper.selectCount(
            Wrappers.<KnowledgeNoteMediaLink>lambdaQuery().eq(KnowledgeNoteMediaLink::getMediaId, mediaId)
        ) + eventMediaLinkMapper.selectCount(
            Wrappers.<EventMediaLink>lambdaQuery().eq(EventMediaLink::getMediaId, mediaId)
        ) + lifeStageMapper.selectCount(
            Wrappers.<LifeStage>lambdaQuery().eq(LifeStage::getCoverMediaId, mediaId)
        ) + yearProfileMapper.selectCount(
            Wrappers.<YearProfile>lambdaQuery().eq(YearProfile::getCoverMediaId, mediaId)
        );
        if (referenceCount > 0 || monthProfileMapper.hasCoverReference(mediaId)) {
            throw new BusinessException(ApiResponse.CONFLICT, "照片仍被引用，无法删除");
        }
    }

    private MediaFile requireVisibleMediaFile(long userId, Long id) {
        Long templateUserId = findTrialAlbumTemplateId();
        MediaFile media = templateUserId == null
            ? mediaFileMapper.selectOne(Wrappers.<MediaFile>lambdaQuery()
                .eq(MediaFile::getId, id)
                .eq(MediaFile::getUserId, userId))
            : mediaFileMapper.selectTrialAlbumMedia(userId, templateUserId, id);
        if (media == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "照片不存在");
        }
        return media;
    }

    private Long findTrialAlbumTemplateId() {
        return collegeLifeIllustrations.findForCurrentTrial().isPresent()
            ? CurrentUser.getTrialTemplateUserId()
            : null;
    }
}
