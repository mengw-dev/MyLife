package cn.mengw21.mylife.module.media.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.diary.entity.DiaryMediaLink;
import cn.mengw21.mylife.module.diary.mapper.DiaryMediaLinkMapper;
import cn.mengw21.mylife.module.event.entity.EventMediaLink;
import cn.mengw21.mylife.module.event.mapper.EventMediaLinkMapper;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNoteMediaLink;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMediaLinkMapper;
import cn.mengw21.mylife.module.media.entity.MediaFile;
import cn.mengw21.mylife.module.media.mapper.MediaFileMapper;
import cn.mengw21.mylife.module.media.service.MediaContent;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.media.service.MediaService;
import cn.mengw21.mylife.module.media.service.MediaStorageService;
import cn.mengw21.mylife.module.media.service.upload.MediaUploadValidator;
import cn.mengw21.mylife.module.media.service.upload.ValidatedMediaUpload;
import cn.mengw21.mylife.module.media.vo.MediaVO;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.entity.LifeStageMediaLink;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMediaLinkMapper;
import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import cn.mengw21.mylife.module.yearprofile.mapper.YearProfileMapper;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    private final MediaFileMapper mediaFileMapper;
    private final MediaUploadValidator mediaUploadValidator;
    private final MediaStorageService mediaStorageService;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final AccountWriteLock accountWriteLock;
    private final DiaryMediaLinkMapper diaryMediaLinkMapper;
    private final LifeStageMediaLinkMapper lifeStageMediaLinkMapper;
    private final KnowledgeNoteMediaLinkMapper knowledgeNoteMediaLinkMapper;
    private final EventMediaLinkMapper eventMediaLinkMapper;
    private final LifeStageMapper lifeStageMapper;
    private final YearProfileMapper yearProfileMapper;

    @Value("${mylife.media-quota-bytes:268435456}")
    private long mediaQuotaBytes;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaVO upload(MultipartFile file, String description) {
        ValidatedMediaUpload upload = mediaUploadValidator.validateUpload(file, description);
        byte[] bytes = upload.bytes();

        long userId = accountWriteLock.lockCurrentUser();
        if (mediaFileMapper.sumOwnedMediaBytes(userId) > mediaQuotaBytes - bytes.length) {
            throw new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE, "照片存储空间已用完");
        }
        String storageKey = mediaStorageService.storeUpload(bytes, userId, upload.extension());

        MediaFile media = new MediaFile();
        media.setUserId(userId);
        media.setStorageKey(storageKey);
        media.setOriginalName(upload.originalName());
        media.setMimeType(upload.mimeType());
        media.setDescription(upload.description());
        media.setWidth(upload.width());
        media.setHeight(upload.height());
        media.setSizeBytes((long) bytes.length);
        media.setSha256(sha256(bytes));
        mediaFileMapper.insert(media);

        return MediaVO.from(media);
    }

    @Override
    public PageResponse<MediaVO> page(long pageNo, long pageSize) {
        Long userId = CurrentUser.requireUserId();
        IPage<MediaFile> result = mediaFileMapper.selectPage(
            new Page<>(pageNo, pageSize),
            Wrappers.<MediaFile>lambdaQuery()
                .eq(MediaFile::getUserId, userId)
                .orderByDesc(MediaFile::getCreatedAt)
                .orderByDesc(MediaFile::getId)
        );
        return PageResponse.of(result, MediaVO::from);
    }

    @Override
    public MediaVO getDetail(Long id) {
        MediaFile media = requireOwnedMediaFile(id);
        return MediaVO.from(media);
    }

    @Override
    public MediaContent getContent(Long id) {
        MediaFile media = requireOwnedMediaFile(id);
        Path path = mediaStorageService.resolve(media.getStorageKey());
        if (!path.toFile().exists()) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "照片文件不存在");
        }
        return new MediaContent(new FileSystemResource(path), media.getMimeType(), media.getOriginalName());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        long userId = accountWriteLock.lockCurrentUser();
        MediaFile media = mediaOwnershipGuard.lockOwnedMediaFileIfPresent(userId, id);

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
        if (referenceCount > 0) {
            throw new BusinessException(ApiResponse.CONFLICT, "照片仍被引用，无法删除");
        }
    }

    private MediaFile requireOwnedMediaFile(Long id) {
        Long userId = CurrentUser.requireUserId();
        MediaFile media = mediaFileMapper.selectOne(
            Wrappers.<MediaFile>lambdaQuery()
                .eq(MediaFile::getId, id)
                .eq(MediaFile::getUserId, userId)
        );
        if (media == null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "照片不存在");
        }
        return media;
    }

    /**
     * SHA-256 十六进制摘要
     */
    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 算法不可用", e);
        }
    }
}
