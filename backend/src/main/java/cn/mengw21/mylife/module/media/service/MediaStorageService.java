package cn.mengw21.mylife.module.media.service;

import cn.mengw21.mylife.module.media.mapper.PendingMediaDeletionMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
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
 *     <li>数据库删除与文件清理任务一同提交，后台重试失败的清理。</li>
 * </ul>
 */
@Service
@Slf4j
public class MediaStorageService {

    /** 私有存储根目录 */
    private final Path rootDir;
    private final PendingMediaDeletionMapper pendingDeletions;

    public MediaStorageService(
        @Value("${mylife.upload-dir:./uploads}") String uploadDir,
        PendingMediaDeletionMapper pendingDeletions
    ) {
        this.rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.pendingDeletions = pendingDeletions;
    }

    /**
     * 保存上传文件（字节数组，便于先做签名校验 / SHA-256 计算）
     *
     * @param bytes  文件字节
     * @param userId 所属用户
     * @param extension 已校验的扩展名，不含点
     * @return storageKey（{userId}/{uuid}.{ext}）
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public String storeUpload(byte[] bytes, Long userId, String extension) {
        String userDirectory = userId.toString();
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path destination = rootDir.resolve(userDirectory).resolve(fileName).normalize();
        Path temporaryFile = destination.resolveSibling(fileName + ".part");
        try {
            Files.createDirectories(destination.getParent());
            Files.write(temporaryFile, bytes);
            Files.move(temporaryFile, destination, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            deleteQuietly(userDirectory + "/" + temporaryFile.getFileName());
            throw new IllegalStateException("文件保存失败", e);
        }
        String storageKey = userDirectory + "/" + fileName;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    deleteFileOrLogFailure(storageKey);
                }
            }
        });
        return storageKey;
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
     * 尝试删除文件，调用方根据结果记录失败或安排重试。
     *
     * @return true 删除成功或文件本就不存在
     */
    public boolean deleteQuietly(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteAfterCommit(String key) {
        pendingDeletions.enqueue(key);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteFileOrLogFailure(key);
            }
        });
    }

    @Scheduled(cron = "${mylife.media-cleanup-cron:0 * * * * *}")
    public void retryPendingDeletions() {
        for (String key : pendingDeletions.listDueKeys()) {
            if (deleteQuietly(key)) {
                pendingDeletions.complete(key);
            } else {
                pendingDeletions.defer(key);
                log.warn("媒体文件待清理，storageKey={}", key);
            }
        }
    }

    private void deleteFileOrLogFailure(String key) {
        if (!deleteQuietly(key)) {
            log.warn("媒体文件待清理，storageKey={}", key);
        }
    }
}
