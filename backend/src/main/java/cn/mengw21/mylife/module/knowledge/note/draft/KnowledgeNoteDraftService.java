package cn.mengw21.mylife.module.knowledge.note.draft;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.knowledge.category.entity.KnowledgeCategory;
import cn.mengw21.mylife.module.knowledge.category.mapper.KnowledgeCategoryMapper;
import cn.mengw21.mylife.module.knowledge.note.dto.KnowledgeNoteSaveRequest;
import cn.mengw21.mylife.module.knowledge.note.service.KnowledgeNoteService;
import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class KnowledgeNoteDraftService {
    public static final String KEY_PATTERN = "(?:new\\.[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}|edit\\.[1-9][0-9]{0,18})";
    private static final int MAX_ACTIVE_DRAFTS = 100;

    private final AccountWriteLock accounts;
    private final KnowledgeNoteService notes;
    private final KnowledgeCategoryMapper categories;
    private final MediaOwnershipGuard media;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public DraftSnapshot get(String key) {
        return findDraft(requireCloudUser(), key).snapshot();
    }

    public List<DraftSummary> list() {
        return jdbc.query("""
            SELECT draft_key, revision, payload ->> '$.title' AS title, updated_at
            FROM knowledge_note_cloud_draft
            WHERE user_id = ? AND payload IS NOT NULL
            ORDER BY updated_at DESC, draft_key
            """, (row, index) -> new DraftSummary(
                row.getString("draft_key"), row.getLong("revision"),
                row.getString("title"), row.getObject("updated_at", LocalDateTime.class)
            ), requireCloudUser());
    }

    @Transactional
    public DraftSnapshot save(String key, long expectedRevision, KnowledgeNoteDraftFields fields) {
        long userId = lockCloudUser();
        boolean editing = key.startsWith("edit.");
        if (editing != (fields.baseVersion() != null)) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "编辑已有笔记的草稿须携带正式记录版本");
        }
        if (editing) requireOwnedNote(userId, parseNoteId(key));
        var stored = findDraft(userId, key);
        var current = stored.snapshot();
        if (stored.publishedId() != null) throw conflict();
        if (current.revision() != expectedRevision) {
            if (fields.equals(current.fields())) return current;
            throw conflict();
        }
        if (current.fields() == null) ensureCapacity(userId);
        if (fields.categoryId() != null && !categories.exists(Wrappers.<KnowledgeCategory>lambdaQuery()
            .eq(KnowledgeCategory::getUserId, userId).eq(KnowledgeCategory::getId, fields.categoryId()))) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "所属分类不存在");
        }
        media.lockOwnedMediaFiles(userId, fields.mediaIds());
        writeDraft(userId, key, expectedRevision + 1, fields, null, null);
        return new DraftSnapshot(expectedRevision + 1, fields);
    }

    @Transactional
    public DraftSnapshot discard(String key, long expectedRevision) {
        long userId = lockCloudUser();
        var current = findDraft(userId, key).snapshot();
        if (current.fields() == null) return current;
        if (current.revision() != expectedRevision) throw conflict();
        writeDraft(userId, key, expectedRevision + 1, null, null, null);
        return new DraftSnapshot(expectedRevision + 1, null);
    }

    @Transactional
    public long publishNew(KnowledgeNoteSaveRequest request, String key, Long revision) {
        if (key == null && revision == null) return notes.create(request);
        if (key == null || !key.startsWith("new.") || revision == null) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "发布新笔记草稿需要创建标识和草稿版本");
        }
        long userId = lockCloudUser();
        var stored = findDraft(userId, key);
        String requestHash = hashCreation(request);
        if (stored.publishedId() != null) {
            // 旧回执直接摘要原请求。升级前已发出的请求仍可按原内容重试。
            if (!requestHash.equals(stored.publicationHash())
                && !hashRequest(request).equals(stored.publicationHash())) {
                throw conflict();
            }
            // 回执只证明当时创建成功；笔记已删除时，不能再返回一个打不开的 ID。
            requireOwnedNote(userId, stored.publishedId());
            return stored.publishedId();
        }
        if (stored.snapshot().revision() != revision) throw conflict();
        long noteId = notes.create(request);
        writeDraft(userId, key, revision + 1, null, noteId, requestHash);
        return noteId;
    }

    @Transactional
    public void publishEdit(long id, KnowledgeNoteSaveRequest request, Long revision) {
        if (revision == null) {
            notes.update(id, request);
            return;
        }
        long userId = lockCloudUser();
        String key = "edit." + id;
        if (findDraft(userId, key).snapshot().revision() != revision) throw conflict();
        notes.update(id, request);
        writeDraft(userId, key, revision + 1, null, null, null);
    }

    private void ensureCapacity(long userId) {
        Integer active = jdbc.queryForObject("""
            SELECT COUNT(*)
            FROM knowledge_note_cloud_draft
            WHERE user_id = ? AND payload IS NOT NULL
            """, Integer.class, userId);
        if (active != null && active >= MAX_ACTIVE_DRAFTS) {
            throw new BusinessException(ApiResponse.CONFLICT, "笔记云草稿已达 100 篇，请先整理草稿");
        }
    }

    private StoredDraft findDraft(long userId, String key) {
        return jdbc.query("""
            SELECT revision, payload, published_id, publication_sha
            FROM knowledge_note_cloud_draft
            WHERE user_id = ? AND draft_key = ?
            """, (row, index) -> new StoredDraft(
                new DraftSnapshot(row.getLong("revision"), decodeFields(row.getString("payload"))),
                row.getObject("published_id", Long.class), row.getString("publication_sha")
            ), userId, key).stream().findFirst().orElseGet(() -> new StoredDraft(new DraftSnapshot(0, null), null, null));
    }

    private void writeDraft(long userId, String key, long revision, KnowledgeNoteDraftFields fields,
                            Long publishedId, String publicationHash) {
        jdbc.update("""
            INSERT INTO knowledge_note_cloud_draft
                (user_id, draft_key, revision, payload, published_id, publication_sha, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3)) AS incoming
            ON DUPLICATE KEY UPDATE revision = incoming.revision, payload = incoming.payload,
                published_id = incoming.published_id, publication_sha = incoming.publication_sha,
                updated_at = incoming.updated_at
            """, userId, key, revision, fields == null ? null : encode(fields), publishedId, publicationHash);
    }

    private String encode(KnowledgeNoteDraftFields fields) {
        try {
            return json.writeValueAsString(fields);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private KnowledgeNoteDraftFields decodeFields(String fields) {
        if (fields == null) return null;
        try {
            return json.readValue(fields, KnowledgeNoteDraftFields.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private void requireOwnedNote(long userId, long noteId) {
        if (!Boolean.TRUE.equals(jdbc.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM knowledge_note WHERE user_id = ? AND id = ?)",
            Boolean.class, userId, noteId
        ))) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "知识笔记不存在");
        }
    }

    /** 只比较创建时实际写入的字段；照片按首次出现的顺序去重，空附件统一为空列表。 */
    private String hashCreation(KnowledgeNoteSaveRequest request) {
        List<Long> mediaIds = request.mediaIds() == null ? List.of() : request.mediaIds().stream().distinct().toList();
        return hashRequest(new KnowledgeNoteSaveRequest(
            request.title(), request.contentMarkdown(), request.categoryId(), mediaIds, null
        ));
    }

    private String hashRequest(KnowledgeNoteSaveRequest request) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(request)));
        } catch (NoSuchAlgorithmException | JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private long parseNoteId(String key) {
        try {
            return Long.parseLong(key.substring(5));
        } catch (NumberFormatException exception) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "无效的笔记标识");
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
        return new BusinessException(ApiResponse.CLOUD_DRAFT_CONFLICT, "另一处已修改笔记草稿，请先核对或另存副本");
    }

    public record DraftSnapshot(
        long revision,
        KnowledgeNoteDraftFields fields
    ) { }

    public record DraftSummary(
        String key,
        long revision,
        String title,
        LocalDateTime updatedAt
    ) { }

    private record StoredDraft(
        DraftSnapshot snapshot,
        Long publishedId,
        String publicationHash
    ) { }
}
