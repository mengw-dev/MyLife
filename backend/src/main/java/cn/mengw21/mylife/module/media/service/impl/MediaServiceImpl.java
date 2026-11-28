package cn.mengw21.mylife.module.media.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.api.PageResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.diary.entity.DiaryMedia;
import cn.mengw21.mylife.module.diary.mapper.DiaryMediaMapper;
import cn.mengw21.mylife.module.event.entity.EventMediaLink;
import cn.mengw21.mylife.module.event.mapper.EventMediaLinkMapper;
import cn.mengw21.mylife.module.knowledge.note.entity.KnowledgeNoteMedia;
import cn.mengw21.mylife.module.knowledge.note.mapper.KnowledgeNoteMediaMapper;
import cn.mengw21.mylife.module.media.entity.MediaFile;
import cn.mengw21.mylife.module.media.mapper.MediaFileMapper;
import cn.mengw21.mylife.module.media.service.MediaContent;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.media.service.MediaService;
import cn.mengw21.mylife.module.media.service.MediaStorageService;
import cn.mengw21.mylife.module.media.vo.MediaVO;
import cn.mengw21.mylife.module.stage.entity.LifeStage;
import cn.mengw21.mylife.module.stage.entity.LifeStageMedia;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMapper;
import cn.mengw21.mylife.module.stage.mapper.LifeStageMediaMapper;
import cn.mengw21.mylife.module.yearprofile.entity.YearProfile;
import cn.mengw21.mylife.module.yearprofile.mapper.YearProfileMapper;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 照片服务实现（《04-项目开发规范》第 9 节 文件上传规范）
 * <ul>
 *     <li>白名单：JPEG / PNG / WebP / GIF，单张最大 10MB（multipart 限制兜底）；</li>
 *     <li>校验文件真实签名（魔数），不信任扩展名与客户端声明的 MIME；</li>
 *     <li>文件名由服务端生成 UUID，保存到按用户隔离的私有目录；</li>
 *     <li>删除前检查全部引用关系，被引用返回 409。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaServiceImpl implements MediaService {

    /** 允许的扩展名白名单（PRD 9：JPEG、PNG、WebP、GIF） */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "gif");

    /** 单张最大体积（字节），与 spring.servlet.multipart.max-file-size 保持一致 */
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private static final long MAX_PIXELS = 20_000_000;
    private static final int MAX_ORIGINAL_NAME_LENGTH = 255;

    /**
     * 扩展名 → 魔数前缀（文件真实签名校验）
     */
    private static final Map<String, byte[][]> MAGIC_BYTES = Map.of(
        "jpg", new byte[][]{{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}},
        "jpeg", new byte[][]{{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}},
        "png", new byte[][]{{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}},
        "gif", new byte[][]{{0x47, 0x49, 0x46, 0x38}},
        "webp", new byte[][]{{0x52, 0x49, 0x46, 0x46}}
    );

    /** WebP：RIFF 头 + 第 8-11 字节为 WEBP 标识 */
    private static final byte[] WEBP_MARK = {0x57, 0x45, 0x42, 0x50};

    private final MediaFileMapper mediaFileMapper;
    private final MediaStorageService mediaStorageService;
    private final MediaOwnershipGuard mediaOwnershipGuard;
    private final AccountWriteLock accountWriteLock;
    private final DiaryMediaMapper diaryMediaMapper;
    private final LifeStageMediaMapper lifeStageMediaMapper;
    private final KnowledgeNoteMediaMapper knowledgeNoteMediaMapper;
    private final EventMediaLinkMapper eventMediaLinkMapper;
    private final LifeStageMapper lifeStageMapper;
    private final YearProfileMapper yearProfileMapper;

    @Value("${mylife.media-quota-bytes:268435456}")
    private long mediaQuotaBytes;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MediaVO upload(MultipartFile file, String description) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请选择要上传的文件");
        }

        String normalizedDescription = description == null || description.isBlank() ? null : description.strip();
        if (normalizedDescription != null && normalizedDescription.length() > 500) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "照片描述最长 500 字");
        }

        String originalName = file.getOriginalFilename();
        if (originalName != null && originalName.codePointCount(0, originalName.length()) > MAX_ORIGINAL_NAME_LENGTH) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "照片文件名最长 255 字符");
        }
        String ext = resolveExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(ApiResponse.UNSUPPORTED_MEDIA_TYPE, "不支持的文件类型（仅支持 JPEG / PNG / WebP / GIF）");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "文件读取失败");
        }
        if (bytes.length == 0) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "文件内容为空");
        }
        if (bytes.length > MAX_FILE_SIZE) {
            throw new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE, "文件大小超过限制（最大 10MB）");
        }
        if (!matchesFileSignature(ext, bytes)) {
            // 扩展名与真实内容不符，拒绝伪装文件
            throw new BusinessException(ApiResponse.UNSUPPORTED_MEDIA_TYPE, "文件内容与扩展名不符，已拒绝上传");
        }

        // 文件签名通过校验后，按已验证的格式记录 MIME。
        String mimeType = resolveMimeType(ext);

        MediaFile media = new MediaFile();
        validateImageAndSetDimensions(bytes, media);
        long userId = accountWriteLock.lockCurrentUser();
        if (mediaFileMapper.usedBytes(userId) > mediaQuotaBytes - bytes.length) {
            throw new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE, "照片存储空间已用完");
        }
        String storageKey = mediaStorageService.store(bytes, userId, ext);
        media.setUserId(userId);
        media.setStorageKey(storageKey);
        media.setOriginalName(originalName);
        media.setMimeType(mimeType);
        media.setDescription(normalizedDescription);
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
        MediaFile media = requireOwnedMedia(id);
        return MediaVO.from(media);
    }

    @Override
    public MediaContent getContent(Long id) {
        MediaFile media = requireOwnedMedia(id);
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

        // 引用检查：任一引用存在即拒绝删除（409）
        long refCount = diaryMediaMapper.selectCount(
                Wrappers.<DiaryMedia>lambdaQuery().eq(DiaryMedia::getMediaId, id))
            + lifeStageMediaMapper.selectCount(
                Wrappers.<LifeStageMedia>lambdaQuery().eq(LifeStageMedia::getMediaId, id))
            + knowledgeNoteMediaMapper.selectCount(
                Wrappers.<KnowledgeNoteMedia>lambdaQuery().eq(KnowledgeNoteMedia::getMediaId, id))
            + eventMediaLinkMapper.selectCount(
                Wrappers.<EventMediaLink>lambdaQuery().eq(EventMediaLink::getMediaId, id))
            + lifeStageMapper.selectCount(
                Wrappers.<LifeStage>lambdaQuery().eq(LifeStage::getCoverMediaId, id))
            + yearProfileMapper.selectCount(
                Wrappers.<YearProfile>lambdaQuery().eq(YearProfile::getCoverMediaId, id));
        if (refCount > 0) {
            throw new BusinessException(ApiResponse.CONFLICT, "照片仍被引用，无法删除");
        }

        // 事务提交后才删除物理文件。
        mediaFileMapper.deleteById(media.getId());
        mediaStorageService.deleteAfterCommit(media.getStorageKey());
    }

    /**
     * 校验照片存在且属于当前用户（跨用户 → 404）
     */
    private MediaFile requireOwnedMedia(Long id) {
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
     * 从原始文件名解析扩展名（小写），无法解析时返回空串
     */
    private String resolveExtension(String originalName) {
        if (originalName == null || !originalName.contains(".")) {
            return "";
        }
        return originalName.substring(originalName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 魔数校验：文件头必须匹配扩展名对应的真实签名
     */
    private boolean matchesFileSignature(String ext, byte[] bytes) {
        byte[][] signatures = MAGIC_BYTES.get(ext);
        if (signatures == null) {
            return false;
        }
        for (byte[] signature : signatures) {
            if (startsWith(bytes, signature)) {
                // WebP 额外校验第 8-11 字节的 WEBP 标识
                if ("webp".equals(ext)) {
                    return bytes.length > 11 && startsWith(bytes, 8, WEBP_MARK);
                }
                return true;
            }
        }
        return false;
    }

    private boolean startsWith(byte[] bytes, byte[] prefix) {
        return startsWith(bytes, 0, prefix);
    }

    private boolean startsWith(byte[] bytes, int offset, byte[] prefix) {
        if (bytes.length - offset < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[offset + i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 按扩展名归一出服务端认可的 MIME 类型
     */
    private String resolveMimeType(String ext) {
        return switch (ext) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "gif" -> "image/gif";
            default -> "application/octet-stream";
        };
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

    private void validateImageAndSetDimensions(byte[] bytes, MediaFile media) {
        try (var in = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new BusinessException(ApiResponse.UNSUPPORTED_MEDIA_TYPE, "照片无法解码");
            }
            var reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > MAX_PIXELS) {
                    throw new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE, "照片像素超过 2000 万");
                }
                reader.read(0);
                media.setWidth(width);
                media.setHeight(height);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new BusinessException(ApiResponse.UNSUPPORTED_MEDIA_TYPE, "照片无法解码");
        }
    }
}
