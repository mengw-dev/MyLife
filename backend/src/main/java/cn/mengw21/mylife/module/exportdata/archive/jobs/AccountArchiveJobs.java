package cn.mengw21.mylife.module.exportdata.archive.jobs;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaStorageService;
import cn.mengw21.mylife.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountArchiveJobs {

    private final JdbcTemplate jdbc;
    private final AccountWriteLock accounts;
    private final MediaStorageService deletionQueue;

    public JobStatus latest() {
        return findLatest(requireOwner());
    }

    @Transactional
    public JobStatus enqueue() {
        requireOwner();
        long owner = accounts.lockCurrentUser();
        JobStatus current = findLatest(owner);
        if (current != null && ("queued".equals(current.status()) || "running".equals(current.status()))) {
            return current;
        }
        String id = UUID.randomUUID().toString();
        jdbc.update("""
            INSERT INTO account_archive_job (id, user_id, status, updated_at) VALUES (?, ?, 'queued', UTC_TIMESTAMP(3))
            """, id, owner);
        return new JobStatus(id, "queued", null);
    }

    public String requireDownloadKey(String id) {
        return jdbc.query("""
            SELECT storage_key FROM account_archive_job WHERE id = ? AND user_id = ? AND status = 'ready'
                AND updated_at >= UTC_TIMESTAMP(3) - INTERVAL 1 DAY
            """, (row, index) -> row.getString(1), id, requireOwner()).stream().findFirst()
            .orElseThrow(() -> new BusinessException(ApiResponse.NOT_FOUND, "导出资料尚未就绪或已过期"));
    }

    @Transactional
    public Run claim() {
        var rows = jdbc.query("""
            SELECT id, user_id, storage_key FROM account_archive_job
            WHERE status IN ('queued', 'running') ORDER BY updated_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
            """, (row, index) -> new Candidate(row.getString(1), row.getLong(2), row.getString(3)));
        if (rows.isEmpty()) {
            return null;
        }
        var candidate = rows.getFirst();
        String token = UUID.randomUUID().toString();
        String key = "_exports/" + candidate.owner() + "/" + token + ".zip";
        jdbc.update("""
            UPDATE account_archive_job SET status = 'running', run_token = ?, storage_key = ?, updated_at = UTC_TIMESTAMP(3)
            WHERE id = ?
            """, token, key, candidate.id());
        if (candidate.previousKey() != null) {
            deletionQueue.queueDeletion(candidate.previousKey());
        }
        return new Run(candidate.id(), candidate.owner(), token, key);
    }

    @Transactional
    public void finish(Run run, String error) {
        int changed = jdbc.update("""
            UPDATE account_archive_job
            SET status = ?, error_text = ?, storage_key = ?, updated_at = UTC_TIMESTAMP(3)
            WHERE id = ? AND user_id = ? AND run_token = ? AND status = 'running'
            """, error == null ? "ready" : "failed", error, error == null ? run.key() : null,
            run.id(), run.owner(), run.token());
        if (changed == 1 && error == null) return;

        // 若上次提交成功但应答丢失，补报失败时不能误删已发布的同一份 ZIP。
        if (changed == 0 && isPublished(run)) return;
        // 注销或换代可能早于旧任务的上传完成。重新入队，以覆盖晚到的写入。
        deletionQueue.queueDeletion(run.key());
    }

    private boolean isPublished(Run run) {
        return !jdbc.queryForList("""
            SELECT id FROM account_archive_job
            WHERE id = ? AND user_id = ? AND run_token = ? AND storage_key = ? AND status = 'ready'
            FOR UPDATE
            """, String.class, run.id(), run.owner(), run.token(), run.key()).isEmpty();
    }

    @Transactional
    public void reapExpired() {
        var expired = jdbc.query("""
            SELECT id, user_id, storage_key FROM account_archive_job
            WHERE status IN ('ready', 'failed') AND updated_at < UTC_TIMESTAMP(3) - INTERVAL 1 DAY
            ORDER BY updated_at LIMIT 50 FOR UPDATE SKIP LOCKED
            """, (row, index) -> new Candidate(row.getString(1), row.getLong(2), row.getString(3)));
        for (Candidate row : expired) {
            if (row.previousKey() != null) {
                deletionQueue.queueDeletion(row.previousKey());
            }
            jdbc.update("DELETE FROM account_archive_job WHERE id = ? AND user_id = ?", row.id(), row.owner());
        }
    }

    @Transactional
    public void queueAccountFilesForDeletion(long userId) {
        var keys = jdbc.queryForList("""
            SELECT storage_key FROM account_archive_job
            WHERE user_id = ? AND storage_key IS NOT NULL
            FOR UPDATE
            """, String.class, userId);
        keys.forEach(deletionQueue::queueDeletion);
    }

    private JobStatus findLatest(long owner) {
        return jdbc.query("""
            SELECT id, status, error_text FROM account_archive_job WHERE user_id = ?
                AND (status IN ('queued', 'running') OR updated_at >= UTC_TIMESTAMP(3) - INTERVAL 1 DAY)
            ORDER BY (status IN ('queued', 'running')) DESC, updated_at DESC, id DESC LIMIT 1
            """, (row, index) -> new JobStatus(row.getString(1), row.getString(2), row.getString(3)), owner)
            .stream().findFirst().orElse(null);
    }

    private long requireOwner() {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验账号不能导出完整资料");
        }
        return CurrentUser.requireUserId();
    }

    private record Candidate(
        String id,
        long owner,
        String previousKey
    ) {
    }

    public record JobStatus(
        String id,
        String status,
        String error
    ) {
    }

    public record Run(
        String id,
        long owner,
        String token,
        String key
    ) {
    }
}
