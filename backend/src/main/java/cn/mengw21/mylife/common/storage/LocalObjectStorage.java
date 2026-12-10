package cn.mengw21.mylife.common.storage;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Component
@ConditionalOnProperty(name = "mylife.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalObjectStorage implements PrivateObjectStorage {

    private final Path root;

    public LocalObjectStorage(@Value("${mylife.upload-dir:./uploads}") String directory) {
        root = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public void store(String key, Resource content, long size) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), ".upload-", ".part");
        try (var source = content.getInputStream()) {
            long copied = Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            if (copied != size) throw new IOException("文件长度与预期不符");
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    @Override
    public Resource open(String key) {
        Path file = resolve(key);
        if (!Files.isRegularFile(file)) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "文件不存在");
        }
        return new FileSystemResource(file);
    }

    @Override
    public void delete(String key) throws IOException {
        Files.deleteIfExists(resolve(key));
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root) || path.equals(root)) {
            throw new IllegalArgumentException("无效的文件存储位置");
        }
        return path;
    }
}
