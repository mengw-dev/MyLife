package cn.mengw21.mylife.module.exportdata.archive.jobs;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AccountArchiveJobsTest extends BaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private AccountArchiveJobs jobs;

    @Test
    void lateCompletionQueuesOnlyTheSupersededArtifactAndSurvivesDuplicateReports() throws Exception {
        String jobId = enqueueForNewOwner();
        var first = jobs.claim();
        var current = jobs.claim();
        assertEquals(jobId, first.id());
        assertEquals(jobId, current.id());
        assertEquals(1, pending(first.key()));

        // 模拟前一笔任务清理已完成，此时旧实例才写完原来的对象。
        jdbc.update("DELETE FROM pending_media_deletion WHERE storage_key = ?", first.key());
        jobs.finish(first, null);
        jobs.finish(first, "迟到的失败通知");
        assertEquals(1, pending(first.key()));

        jobs.finish(current, null);
        jobs.finish(current, "成功提交后重复通知");
        assertEquals(0, pending(current.key()));
        assertEquals(current.key(), jdbc.queryForObject("""
            SELECT storage_key FROM account_archive_job WHERE id = ? AND status = 'ready'
            """, String.class, jobId));
    }

    @Test
    void failedGenerationDetachesArtifactAndQueuesItWithTheFailure() throws Exception {
        String jobId = enqueueForNewOwner();
        var run = jobs.claim();
        jobs.finish(run, "生成失败");
        assertEquals(1, pending(run.key()));
        assertNull(jdbc.queryForObject("""
            SELECT storage_key FROM account_archive_job WHERE id = ? AND status = 'failed'
            """, String.class, jobId));
    }

    private String enqueueForNewOwner() throws Exception {
        long userId = currentUserId(registerAndLogin(randomUsername(), "password123"));
        String id = UUID.randomUUID().toString();
        jdbc.update("""
            INSERT INTO account_archive_job (id, user_id, status, updated_at)
            VALUES (?, ?, 'queued', UTC_TIMESTAMP(3))
            """, id, userId);
        return id;
    }

    private int pending(String key) {
        return jdbc.queryForObject(
            "SELECT COUNT(*) FROM pending_media_deletion WHERE storage_key = ?", Integer.class, key
        );
    }
}
