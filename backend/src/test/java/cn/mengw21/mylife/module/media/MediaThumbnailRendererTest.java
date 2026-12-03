package cn.mengw21.mylife.module.media;

import cn.mengw21.mylife.module.media.service.MediaContent;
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
        var renderer = new MediaThumbnailRenderer();
        try (var executor = Executors.newFixedThreadPool(8)) {
            Callable<MediaContent> loadSmall = () -> renderer.render(original, ThumbnailSize.SMALL);
            for (var task : executor.invokeAll(Collections.nCopies(16, loadSmall))) {
                try (var stream = task.get().resource().getInputStream()) {
                    assertEquals(320, ImageIO.read(stream).getWidth());
                }
            }
        }
        assertEquals(1, reads.get());
        try (var stream = renderer.render(original, ThumbnailSize.MEDIUM).resource().getInputStream()) {
            assertEquals(640, ImageIO.read(stream).getWidth());
        }
        assertEquals(2, reads.get());
    }
}
