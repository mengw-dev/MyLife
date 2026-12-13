package cn.mengw21.mylife.module.media.service.thumbnail;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.media.entity.MediaFile;
import cn.mengw21.mylife.module.media.service.MediaContent;
import cn.mengw21.mylife.module.media.service.MediaDecodeBudget;
import lombok.RequiredArgsConstructor;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.function.Supplier;

@Component
@RequiredArgsConstructor
public class MediaThumbnailRenderer {

    private final MediaDecodeBudget decodeBudget;

    // 调用方每次先校验可见性。缓存只使用不可变来源标识，不依赖存储适配器的 Resource 相等语义。
    private final Cache<ThumbnailKey, EncodedThumbnail> thumbnails = Caffeine.newBuilder()
        .maximumWeight(24 * 1024 * 1024)
        .weigher((ThumbnailKey key, EncodedThumbnail value) -> value.bytes().length + 256)
        .expireAfterAccess(Duration.ofMinutes(10))
        .build();

    private record ThumbnailKey(
        Long ownerId,
        Long mediaId,
        String storageKey,
        LocalDate illustrationDate,
        ThumbnailSize size
    ) {
    }

    private record EncodedThumbnail(
        byte[] bytes,
        String format
    ) {
        MediaContent asContent() {
            return new MediaContent(new ByteArrayResource(bytes), "image/" + format, "thumbnail." + format);
        }
    }

    public MediaContent renderPhoto(MediaFile photo, ThumbnailSize size, Supplier<MediaContent> original) {
        var key = new ThumbnailKey(
            photo.getUserId(), photo.getId(), photo.getStorageKey(), photo.getTemplateIllustrationDate(), size
        );
        return thumbnails.get(key, ignored -> encode(original.get(), size)).asContent();
    }

    public MediaContent renderIllustration(LocalDate date, MediaContent original, ThumbnailSize size) {
        var key = new ThumbnailKey(null, null, null, date, size);
        return thumbnails.get(key, ignored -> encode(original, size)).asContent();
    }

    private EncodedThumbnail encode(MediaContent original, ThumbnailSize size) {
        try (var lease = decodeBudget.acquireThumbnail()) {
            BufferedImage image = readFirstFrame(original, size.maxEdge());
            boolean transparent = image.getColorModel().hasAlpha();
            String format = transparent ? "png" : "jpeg";
            var bytes = new ByteArrayOutputStream();
            ImageIO.write(scaleDown(image, size.maxEdge(), transparent), format, bytes);
            return new EncodedThumbnail(bytes.toByteArray(), format);
        } catch (FileNotFoundException cause) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "照片文件不存在");
        } catch (IOException cause) {
            throw new BusinessException(ApiResponse.SYSTEM_ERROR, "暂时无法生成缩略图");
        }
    }

    private BufferedImage readFirstFrame(MediaContent original, int maxEdge) throws IOException {
        try (var stream = original.resource().getInputStream();
             var imageInput = new MemoryCacheImageInputStream(stream)) {
            var readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new IOException("Unsupported image format");
            }
            var reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if ((long) width * height > MediaDecodeBudget.MAX_PIXELS) {
                    throw new IOException("Image exceeds the thumbnail decoder limit");
                }
                // Subsampling bounds the intermediate image before the final proportional resize.
                int step = Math.max(1, Math.max(width, height) / maxEdge);
                var parameters = reader.getDefaultReadParam();
                parameters.setSourceSubsampling(step, step, 0, 0);
                BufferedImage image = reader.read(0, parameters);
                if (image == null) {
                    throw new IOException("Image decoder returned no frame");
                }
                return image;
            } finally {
                reader.dispose();
            }
        }
    }

    private BufferedImage scaleDown(BufferedImage source, int maxEdge, boolean transparent) {
        int longestEdge = Math.max(source.getWidth(), source.getHeight());
        double ratio = Math.min(1.0, (double) maxEdge / longestEdge);
        int width = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int height = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        int type = transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        var thumbnail = new BufferedImage(width, height, type);
        var graphics = thumbnail.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return thumbnail;
    }
}
