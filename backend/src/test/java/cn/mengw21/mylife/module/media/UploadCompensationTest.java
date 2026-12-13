package cn.mengw21.mylife.module.media;

import cn.mengw21.mylife.module.media.service.MediaStorageService;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UploadCompensationTest extends BaseIntegrationTest {

    @Autowired PlatformTransactionManager transactions;
    @Autowired MediaStorageService storage;
    @Autowired JdbcTemplate jdbc;

    @Test
    void successfulUploadCancelsReservationWhileRollbackLeavesDurableCleanup() throws Exception {
        var tx = new TransactionTemplate(transactions);
        String committed = tx.execute(status -> storage.storeUpload(new byte[]{1}, 123L, "png"));
        assertEquals(0, tasks(committed));
        String rolledBack = tx.execute(status -> {
            String key = storage.storeUpload(new byte[]{2}, 123L, "png");
            status.setRollbackOnly();
            return key;
        });
        assertEquals(1, tasks(rolledBack));
        Path file = Path.of(TEST_UPLOAD_DIR).resolve(rolledBack);
        // 模拟进程退出后遗留的文件；测试根目录与真实存储隔离。
        Files.write(file, new byte[]{2});
        Path part = Files.write(file.resolveSibling(".upload-" + file.getFileName() + ".part"), new byte[]{3});
        jdbc.update("UPDATE pending_media_deletion SET next_attempt_at = UTC_TIMESTAMP(3) WHERE storage_key = ?", rolledBack);
        storage.retryPendingDeletions();
        assertTrue(Files.exists(Path.of(TEST_UPLOAD_DIR).resolve(committed)));
        assertFalse(Files.exists(file));
        assertFalse(Files.exists(part));
        assertEquals(0, tasks(rolledBack));
    }

    private int tasks(String key) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM pending_media_deletion WHERE storage_key = ?", Integer.class, key);
    }
}
