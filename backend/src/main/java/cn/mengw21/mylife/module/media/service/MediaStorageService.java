package cn.mengw21.mylife.module.media.service;

import cn.mengw21.mylife.module.media.mapper.PendingMediaDeletionMapper;
import cn.mengw21.mylife.common.storage.PrivateObjectStorage;
import cn.mengw21.mylife.common.tasks.ScheduledJobLock;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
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
@RequiredArgsConstructor
public class MediaStorageService {

    private final PrivateObjectStorage storage;
    private final ScheduledJobLock jobLock;
    private final PendingMediaDeletionMapper pendingDeletions;
    private final UploadCompensation compensation;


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
        String storageKey = userDirectory + "/" + fileName;
        // 先独立提交补偿，再在元数据事务中撤销它并持有行锁直到提交。
        // 事务回滚或进程意外退出时，撤销动作回滚，清理任务仍然可见。
        compensation.reserve(storageKey);
        if (pendingDeletions.complete(storageKey) != 1) {
            throw new IllegalStateException("文件写入预约失效，请重新上传");
        }
        try {
            storage.store(storageKey, new ByteArrayResource(bytes), bytes.length);
        } catch (IOException e) {
            tryDelete(storageKey);
            throw new IllegalStateException("文件保存失败", e);
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    tryDelete(storageKey);
                }
            }
        });
        return storageKey;
    }

    public Resource open(String storageKey) {
        return storage.open(storageKey);
    }

    /**
     * 尝试删除文件，调用方根据结果记录失败或安排重试。
     *
     * @return true 删除成功或文件本就不存在
     */
    private boolean tryDelete(String storageKey) {
        try {
            storage.delete(storageKey);
            return true;
        } catch (IOException | RuntimeException failure) {
            // 存储错误可能包含本地路径或对象地址；只记录可关联的指纹及错误分类。
            var cause = failure.getCause() == null ? failure : failure.getCause();
            log.warn("私有文件待清理，keyHash={}，reason={}",
                Integer.toHexString(storageKey.hashCode()), cause.getClass().getSimpleName());
            return false;
        }
    }

    /** 批量清理及后台作业只投递任务，避免远程删除阻塞已经提交的业务。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public void queueDeletion(String key) {
        pendingDeletions.enqueue(key);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteAfterCommit(String key) {
        queueDeletion(key);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                tryDelete(key);
            }
        });
    }

    @Scheduled(cron = "${mylife.media-cleanup-cron:0 * * * * *}")
    public void retryPendingDeletions() {
        jobLock.runIfAvailable("media-cleanup", this::deletePendingFiles);
    }

    private void deletePendingFiles() {
        for (String key : pendingDeletions.listDueKeys()) {
            compensation.retry(key, this::tryDelete);
        }
    }
}
