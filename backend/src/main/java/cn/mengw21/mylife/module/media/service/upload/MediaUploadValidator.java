package cn.mengw21.mylife.module.media.service.upload;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.media.service.MediaDecodeBudget;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class MediaUploadValidator {

    private final MediaDecodeBudget decodeBudget;

    /** 允许的扩展名白名单（PRD 9：JPEG、PNG、WebP、GIF） */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "gif");

    /** 单张最大体积（字节），与 spring.servlet.multipart.max-file-size 保持一致 */
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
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

    public ValidatedMediaUpload validateUpload(MultipartFile file, String description) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "请选择要上传的文件");
        }

        String normalizedDescription = description == null || description.isBlank()
            ? null
            : description.strip();
        if (normalizedDescription != null && normalizedDescription.length() > 500) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "照片描述最长 500 字");
        }

        String originalName = file.getOriginalFilename();
        if (originalName != null && originalName.codePointCount(0, originalName.length()) > MAX_ORIGINAL_NAME_LENGTH) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "照片文件名最长 255 字符");
        }
        String extension = resolveExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BusinessException(
                ApiResponse.UNSUPPORTED_MEDIA_TYPE,
                "不支持的文件类型（仅支持 JPEG / PNG / WebP / GIF）"
            );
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
        if (!matchesFileSignature(extension, bytes)) {
            throw new BusinessException(ApiResponse.UNSUPPORTED_MEDIA_TYPE, "文件内容与扩展名不符，已拒绝上传");
        }

        ImageDimensions dimensions = readValidatedImageDimensions(bytes);
        return new ValidatedMediaUpload(
            bytes,
            originalName,
            extension,
            resolveMimeType(extension),
            normalizedDescription,
            dimensions.width(),
            dimensions.height()
        );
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
    private boolean matchesFileSignature(String extension, byte[] bytes) {
        byte[][] signatures = MAGIC_BYTES.get(extension);
        if (signatures == null) {
            return false;
        }
        for (byte[] signature : signatures) {
            if (startsWith(bytes, 0, signature)) {
                // WebP 额外校验第 8-11 字节的 WEBP 标识
                if ("webp".equals(extension)) {
                    return bytes.length > 11 && startsWith(bytes, 8, WEBP_MARK);
                }
                return true;
            }
        }
        return false;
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
    private String resolveMimeType(String extension) {
        return switch (extension) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "gif" -> "image/gif";
            default -> "application/octet-stream";
        };
    }

    private ImageDimensions readValidatedImageDimensions(byte[] bytes) {
        try (var lease = decodeBudget.acquireUpload();
             var in = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new BusinessException(ApiResponse.UNSUPPORTED_MEDIA_TYPE, "照片无法解码");
            }
            var reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > MediaDecodeBudget.MAX_PIXELS) {
                    throw new BusinessException(ApiResponse.PAYLOAD_TOO_LARGE, "照片像素超过 2000 万");
                }
                reader.read(0);
                return new ImageDimensions(width, height);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new BusinessException(ApiResponse.UNSUPPORTED_MEDIA_TYPE, "照片无法解码");
        }
    }
    private record ImageDimensions(
        int width,
        int height
    ) {
    }
}
