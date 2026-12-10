package cn.mengw21.mylife.common.storage;

import cn.mengw21.mylife.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ByteArrayResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LocalObjectStorageTest {

    @TempDir
    Path root;

    @Test
    void localMediaRoundTripsAndDeletionIsIdempotent() throws IOException {
        var storage = new LocalObjectStorage(root.toString());
        var bytes = new byte[]{1, 2, 3};
        storage.store("17/old-key.png", new ByteArrayResource(bytes), bytes.length);
        try (var stream = storage.open("17/old-key.png").getInputStream()) {
            assertArrayEquals(bytes, stream.readAllBytes());
        }
        storage.delete("17/old-key.png");
        storage.delete("17/old-key.png");
        assertThrows(BusinessException.class, () -> storage.open("17/old-key.png"));
    }

    @Test
    void failedWritesLeaveNoObjectOrTemporaryFile() throws IOException {
        var storage = new LocalObjectStorage(root.toString());
        assertThrows(IOException.class, () -> storage.store(
            "17/partial.png", new ByteArrayResource(new byte[]{1}), 2
        ));
        try (var files = Files.list(root.resolve("17"))) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void rejectsPathsOutsideTheStorageRoot() {
        var storage = new LocalObjectStorage(root.toString());
        assertThrows(IllegalArgumentException.class, () -> storage.open("../other.png"));
    }
}
