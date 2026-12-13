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
        // 将临时文件和最终文件绑定到同一服务端生成的唯一键，崩溃后可由同一任务清理。
        Path temp = pendingWrite(target);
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
        Path file = resolve(key);
        Files.deleteIfExists(pendingWrite(file));
        Files.deleteIfExists(file);
    }

    private Path pendingWrite(Path target) {
        return target.resolveSibling(".upload-" + target.getFileName() + ".part");
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root) || path.equals(root)) {
            throw new IllegalArgumentException("无效的文件存储位置");
        }
        return path;
    }
}
