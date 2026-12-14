package cn.mengw21.mylife.module.diary.draft;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.diary.dto.DiarySaveRequest;
import cn.mengw21.mylife.module.diary.creation.DiaryCreationReceiptMapper;
import cn.mengw21.mylife.module.diary.service.DiaryService;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.module.stage.service.LifeStageOwnershipGuard;
import cn.mengw21.mylife.security.CurrentUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DiaryDraftService {

    static final String KEY_PATTERN = "(?:new\\.[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}|edit\\.[1-9][0-9]{0,18})";
    private static final int MAX_ACTIVE_DRAFTS = 100;

    private final AccountWriteLock accounts;
    private final DiaryService diaries;
    private final DiaryCreationReceiptMapper creations;
    private final MediaOwnershipGuard media;
    private final LifeStageOwnershipGuard stages;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public DraftSnapshot get(String key) {
        return read(requireCloudUser(), key);
    }

    public List<DraftSummary> list() {
        return jdbc.query("""
            SELECT draft_key, revision, payload ->> '$.title' AS title,
                   payload ->> '$.recordDate' AS record_date, updated_at
            FROM diary_cloud_draft
            WHERE user_id = ? AND payload IS NOT NULL
            ORDER BY updated_at DESC, draft_key
            """, (row, index) -> new DraftSummary(
                row.getString("draft_key"),
                row.getLong("revision"),
                row.getString("title"),
                LocalDate.parse(row.getString("record_date")),
                row.getObject("updated_at", LocalDateTime.class)
            ), requireCloudUser());
    }

    @Transactional
    public DraftSnapshot save(String key, long expectedRevision, DiaryDraftFields fields) {
        long userId = lockCloudUser();
        if (key.startsWith("edit.")) {
            // 云草稿只供普通账号使用。自动保存只核对归属，不重复装载正文和照片。
            if (!Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM diary WHERE user_id = ? AND id = ?)",
                Boolean.class, userId, parseDiaryId(key)
            ))) {
                throw new BusinessException(ApiResponse.NOT_FOUND, "日记不存在");
            }
            if (fields.baseVersion() == null) {
                throw new BusinessException(ApiResponse.PARAM_ERROR, "已有日记的云草稿需要正式记录版本");
            }
        } else {
            if (fields.baseVersion() != null) {
                throw new BusinessException(ApiResponse.PARAM_ERROR, "新日记草稿不可提供正式记录版本");
            }
            if (creations.findReceipt(userId, key.substring(4)) != null) throw conflict();
        }
        var current = read(userId, key);
        if (current.revision() != expectedRevision) {
            // 保存响应丢失时，可以安全重发相同内容。
            if (fields.equals(current.fields())) return current;
            throw conflict();
        }
        if (current.fields() == null) {
            Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM diary_cloud_draft WHERE user_id = ? AND payload IS NOT NULL
                """, Integer.class, userId);
            if (count != null && count >= MAX_ACTIVE_DRAFTS) {
                throw new BusinessException(ApiResponse.CONFLICT, "云草稿已达 100 篇，请先整理草稿");
            }
        }
        media.lockOwnedMediaFiles(userId, fields.mediaIds());
        stages.verifyOwnedStageIfPresent(userId, fields.stageId());
        write(userId, key, expectedRevision + 1, fields);
        return new DraftSnapshot(expectedRevision + 1, fields);
    }

    @Transactional
    public DraftSnapshot discard(String key, long revision) {
        long userId = lockCloudUser();
        var current = read(userId, key);
        if (current.fields() == null) return current;
        if (current.revision() != revision) throw conflict();
        write(userId, key, revision + 1, null);
        return new DraftSnapshot(revision + 1, null);
    }

    @Transactional
    public long publishNew(DiarySaveRequest request, String requestKey, Long revision) {
        if (revision == null) return diaries.create(request, requestKey);
        long userId = lockCloudUser();
        if (requestKey == null) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "发布云草稿时需要创建标识");
        }
        String key = "new." + requestKey;
        var current = read(userId, key);
        // 空草稿可能是上一请求已提交。由日记创建回执判断同一请求是否可重放。
        if (current.revision() != revision
            && (current.fields() != null || creations.findReceipt(userId, requestKey) == null)) throw conflict();
        long id = diaries.create(request, requestKey);
        clearIfCurrent(userId, key, revision);
        return id;
    }

    @Transactional
    public void publishEdit(long id, DiarySaveRequest request, Long revision) {
        if (revision == null) {
            diaries.update(id, request);
            return;
        }
        long userId = lockCloudUser();
        String key = "edit." + id;
        if (read(userId, key).revision() != revision) throw conflict();
        diaries.update(id, request);
        clearIfCurrent(userId, key, revision);
    }

    private void clearIfCurrent(long userId, String key, long revision) {
        if (read(userId, key).revision() == revision) {
            write(userId, key, revision + 1, null);
        }
    }

    private DraftSnapshot read(long userId, String key) {
        return jdbc.query("""
            SELECT revision, payload FROM diary_cloud_draft WHERE user_id = ? AND draft_key = ?
            """, (row, index) -> new DraftSnapshot(row.getLong(1), decode(row.getString(2))), userId, key)
            .stream().findFirst().orElseGet(() -> new DraftSnapshot(0, null));
    }

    private void write(long userId, String key, long revision, DiaryDraftFields fields) {
        jdbc.update("""
            INSERT INTO diary_cloud_draft (user_id, draft_key, revision, payload, updated_at)
            VALUES (?, ?, ?, ?, UTC_TIMESTAMP(3)) AS incoming
            ON DUPLICATE KEY UPDATE revision = incoming.revision, payload = incoming.payload, updated_at = incoming.updated_at
            """, userId, key, revision, encode(fields));
    }

    private String encode(DiaryDraftFields fields) {
        if (fields == null) return null;
        try {
            return json.writeValueAsString(fields);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private DiaryDraftFields decode(String fields) {
        if (fields == null) return null;
        try {
            return json.readValue(fields, DiaryDraftFields.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private long parseDiaryId(String key) {
        try {
            return Long.parseLong(key.substring(5));
        } catch (NumberFormatException exception) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "无效的日记标识");
        }
    }

    private long lockCloudUser() {
        requireCloudUser();
        return accounts.lockCurrentUser();
    }

    private long requireCloudUser() {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验账号使用本地草稿");
        }
        return CurrentUser.requireUserId();
    }

    private BusinessException conflict() {
        return new BusinessException(ApiResponse.CLOUD_DRAFT_CONFLICT, "另一处已修改云草稿，请先核对或保留这份为副本");
    }

    public record DraftSnapshot(long revision, DiaryDraftFields fields) {
    }

    public record DraftSummary(
        String key,
        long revision,
        String title,
        LocalDate recordDate,
        LocalDateTime updatedAt
    ) {
    }
}
