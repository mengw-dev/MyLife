package cn.mengw21.mylife.module.media.service;

import cn.mengw21.mylife.module.media.mapper.PendingMediaDeletionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Predicate;

/** 新文件的落盘补偿和常规清理共用持久队列。只处理服务端明确登记过的键。 */
@Service
@RequiredArgsConstructor
public class UploadCompensation {

    private final PendingMediaDeletionMapper pending;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void reserve(String key) {
        pending.reserveUpload(key);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void retry(String key, Predicate<String> removeFile) {
        // 到期列表可能来自较早的快照；按主键锁定后复核，绝不能删除仍在上传的文件。
        if (pending.lockDueKey(key) == null) {
            return;
        }
        if (removeFile.test(key)) {
            pending.complete(key);
        } else {
            pending.defer(key);
        }
    }
}
