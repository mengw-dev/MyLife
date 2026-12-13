package cn.mengw21.mylife.module.media;

import cn.mengw21.mylife.module.media.entity.MediaFile;
import cn.mengw21.mylife.module.media.service.MediaContent;
import cn.mengw21.mylife.module.media.service.MediaDecodeBudget;
import cn.mengw21.mylife.module.media.service.thumbnail.MediaThumbnailRenderer;
import cn.mengw21.mylife.module.media.service.thumbnail.ThumbnailSize;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MediaThumbnailRendererTest {

    @Test
    void concurrentRequestsShareOneDecodePerSourceAndSize() throws Exception {
        var source = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB), "jpeg", source);
        var reads = new AtomicInteger();
        var resource = new ByteArrayResource(source.toByteArray()) {
            @Override
            public InputStream getInputStream() throws IOException {
                reads.incrementAndGet();
                return super.getInputStream();
            }
        };
        var original = new MediaContent(resource, "image/jpeg", "source.jpg");
        var photo = photo(1L, 11L, "1/original.jpg");
        var renderer = new MediaThumbnailRenderer(new MediaDecodeBudget());
        try (var executor = Executors.newFixedThreadPool(8)) {
            Callable<MediaContent> loadSmall = () -> renderer.renderPhoto(photo, ThumbnailSize.SMALL, () -> original);
            for (var task : executor.invokeAll(Collections.nCopies(16, loadSmall))) {
                try (var stream = task.get().resource().getInputStream()) {
                    assertEquals(320, ImageIO.read(stream).getWidth());
                }
            }
        }
        assertEquals(1, reads.get());
        try (var stream = renderer.renderPhoto(photo, ThumbnailSize.MEDIUM, () -> original).resource().getInputStream()) {
            assertEquals(640, ImageIO.read(stream).getWidth());
        }
        assertEquals(2, reads.get());
    }

    @Test
    void cacheOpensEachDistinctPhotoOnlyOnceEvenWhenSourceDescriptionsAreIdentical() throws IOException {
        var renderer = new MediaThumbnailRenderer(new MediaDecodeBudget());
        var image = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB), "png", image);
        var original = new MediaContent(new ByteArrayResource(image.toByteArray()), "image/png", "same.png");
        var opens = new AtomicInteger();
        for (var photo : java.util.List.of(
            photo(1L, 10L, "1/first.png"),
            photo(1L, 11L, "1/second.png"),
            photo(2L, 12L, "2/third.png"),
            photo(1L, 10L, "1/first.png")
        )) {
            renderer.renderPhoto(photo, ThumbnailSize.SMALL, () -> {
                opens.incrementAndGet();
                return original;
            });
        }
        assertEquals(3, opens.get());
    }

    private MediaFile photo(long owner, long id, String storageKey) {
        var photo = new MediaFile();
        photo.setUserId(owner);
        photo.setId(id);
        photo.setStorageKey(storageKey);
        return photo;
    }
}
