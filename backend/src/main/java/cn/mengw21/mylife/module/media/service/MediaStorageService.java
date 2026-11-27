package cn.mengw21.mylife.module.media.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * 媒体文件存储服务（《04-项目开发规范》第 9 节 文件上传规范）
 * <ul>
 *     <li>文件名由服务端生成 UUID，不使用客户端文件名作为存储路径；</li>
 *     <li>文件按用户隔离保存在私有目录（非公开目录）；</li>
 *     <li>storageKey 为相对私有目录的路径，数据库只存元数据；</li>
 *     <li>数据库事务与文件系统不是同一个事务，删除失败只记日志不影响业务。</li>
 * </ul>
 */
@Service
@Slf4j
public class MediaStorageService {

    /** 私有存储根目录 */
    private final Path rootDir;

    public MediaStorageService(@Value("${mylife.upload-dir:./uploads}") String uploadDir) {
        this.rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    /**
     * 保存上传文件（字节数组，便于先做签名校验 / SHA-256 计算）
     *
     * @param bytes  文件字节
     * @param userId 所属用户
     * @param ext    扩展名（已通过白名单校验，不含点）
     * @return storageKey（{userId}/{uuid}.{ext}）
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String store(byte[] bytes, Long userId, String ext) {
        String dir = userId.toString();
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path dest = rootDir.resolve(dir).resolve(fileName).normalize();
        Path temp = dest.resolveSibling(fileName + ".part");
        try {
            Files.createDirectories(dest.getParent());
            Files.write(temp, bytes);
            Files.move(temp, dest, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            deleteQuietly(dir + "/" + temp.getFileName());
            throw new IllegalStateException("文件保存失败", e);
        }
        String key = dir + "/" + fileName;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    removeFile(key);
                }
            }
        });
        return key;
    }

    /**
     * 解析 storageKey 对应的绝对路径
     */
    public Path resolve(String storageKey) {
        Path path = rootDir.resolve(storageKey).normalize();
        if (!path.startsWith(rootDir) || path.equals(rootDir)) {
            throw new IllegalArgumentException("无效的媒体存储位置");
        }
        return path;
    }

    /**
     * 静默删除文件（文件系统失败只记日志，不影响数据库事务）
     *
     * @return true 删除成功或文件本就不存在
     */
    public boolean deleteQuietly(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
            return true;
        } catch (IOException e) {
            // 文件系统与数据库不是同一个事务：失败只记日志
            return false;
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteAfterCommit(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                removeFile(key);
            }
        });
    }

    private void removeFile(String key) {
        if (!deleteQuietly(key)) {
            log.warn("媒体文件待清理，storageKey={}", key);
        }
    }
}
