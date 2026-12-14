package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.module.media.service.MediaDecodeBudget;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountArchiveFlowTest extends BaseIntegrationTest {

    private static final String ARCHIVE = "/api/v1/exports/archive";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MediaDecodeBudget decodeBudget;

    @Test
    void replayUsesVerifiedReceiptEvenWhenNoDecoderIsAvailable() throws Exception {
        var source = registerAndLogin(randomUsername(), "password123");
        var target = registerAndLogin(randomUsername(), "password123");
        uploadPng(source);
        String categories = "/api/v1/knowledge/categories";
        long parent = createRecord(source, categories, Map.of("name", "课程"));
        createRecord(source, categories, Map.of("name", "语文", "parentId", Long.toString(parent)));
        String path = "/api/v1/imports/archive";
        byte[] payload = export(source);
        var preview = mockMvc.perform(withCsrf(post(path + "/inspect"), fetchCsrfToken()).session(target)
                .contentType("application/zip").content(payload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.counts.knowledgeCategories").value(2))
            .andReturn();
        String key = objectMapper.readTree(preview.getResponse().getContentAsByteArray())
            .at("/data/confirmation").asText();
        var first = mockMvc.perform(withCsrf(post(path), fetchCsrfToken()).session(target)
                .header("X-Archive-Confirmation", key).contentType("application/zip").content(payload))
            .andExpect(status().isOk()).andReturn();
        var expected = objectMapper.readTree(first.getResponse().getContentAsByteArray()).path("data");
        try (var lease = decodeBudget.acquireUpload()) {
            for (String endpoint : List.of(path + "/inspect", path)) {
                var replay = mockMvc.perform(withCsrf(post(endpoint), fetchCsrfToken()).session(target)
                        .header("X-Archive-Confirmation", key).contentType("application/zip").content(payload))
                    .andExpect(status().isOk()).andReturn();
                assertEquals(expected, objectMapper.readTree(replay.getResponse().getContentAsByteArray()).path("data"));
            }
        }
        assertEquals(1, archiveEntries(export(target)).path("photos").size());
    }

    @Test
    void exportDoesNotReplaceTheRegisteredChecksumWithAChangedOriginal() throws Exception {
        var owner = registerAndLogin(randomUsername(), "password123");
        long id = uploadPng(owner);
        String key = jdbc.queryForObject("SELECT storage_key FROM media_file WHERE id = ?", String.class, id);
        byte[] changed = pngBytes();
        changed[changed.length - 1] ^= 1;
        java.nio.file.Files.write(java.nio.file.Path.of(TEST_UPLOAD_DIR).resolve(key), changed);
        mockMvc.perform(withCsrf(post(ARCHIVE), fetchCsrfToken()).session(owner))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(40901));
    }

    @Test
    void inspectChecksTargetQuotaBeforeRestoringPhotos() throws Exception {
        var owner = registerAndLogin(randomUsername(), "password123");
        var receiver = registerAndLogin(randomUsername(), "password123");
        uploadPng(owner);
        long targetPhoto = uploadPng(receiver);
        jdbc.update("UPDATE media_file SET size_bytes = ? WHERE id = ?", 268435456L, targetPhoto);
        mockMvc.perform(withCsrf(post("/api/v1/imports/archive/inspect"), fetchCsrfToken()).session(receiver)
                .contentType("application/zip").content(export(owner)))
            .andExpect(status().isPayloadTooLarge());
    }

    @Test
    void exportsPrivateOriginalsAndRecordLinksWithoutOtherAccounts() throws Exception {
        var own = registerAndLogin(randomUsername(), "password123");
        var other = registerAndLogin(randomUsername(), "password123");
        long photoId = uploadPng(own);
        long otherPhotoId = uploadPng(other);
        long diaryId = createDiary(own, "2026-11-30", List.of(photoId));
        createDiary(other, "2026-12-01", List.of(otherPhotoId));
        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2026/11"), fetchCsrfToken()).session(own)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of(
                    "title", "十一月的回顾", "summary", "回顾正文", "coverMediaId", Long.toString(photoId)
                ))))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2026/12"), fetchCsrfToken()).session(other)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"其他账号的回顾\"}"))
            .andExpect(status().isOk());

        long categoryId = createRecord(own, "/api/v1/knowledge/categories", Map.of("name", "知识分类"));
        createRecord(own, "/api/v1/knowledge/notes", Map.of(
            "categoryId", Long.toString(categoryId), "title", "归档笔记",
            "contentMarkdown", "正文", "mediaIds", List.of(Long.toString(photoId))
        ));
        long stageId = createRecord(own, "/api/v1/life-stages", Map.of("name", "测试阶段", "startDate", "2020-01-01"));
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}/media", stageId), fetchCsrfToken())
                .session(own).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("mediaIds", List.of(Long.toString(photoId))))))
            .andExpect(status().isOk());

        mockMvc.perform(withCsrf(post(ARCHIVE), fetchCsrfToken())).andExpect(status().isUnauthorized());
        var result = mockMvc.perform(withCsrf(post(ARCHIVE), fetchCsrfToken()).session(own))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/zip"))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andReturn();

        var entries = new HashMap<String, byte[]>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entries.put(entry.getName(), zip.readAllBytes());
            }
        }
        String photoPath = "photos/" + photoId + ".png";
        assertEquals(2, entries.size());
        assertArrayEquals(pngBytes(), entries.get(photoPath));
        assertFalse(entries.containsKey("photos/" + otherPhotoId + ".png"));
        JsonNode records = objectMapper.readTree(entries.get("records.json"));
        assertEquals(2, records.path("schemaVersion").asInt());
        assertEquals(1, records.path("diaries").size());
        assertEquals(1, records.path("monthProfiles").size());
        assertEquals("十一月的回顾", records.at("/monthProfiles/0/title").asText());
        assertEquals("回顾正文", records.at("/monthProfiles/0/summary").asText());
        assertEquals(Long.toString(photoId), records.at("/monthProfiles/0/coverMediaId").asText());
        assertEquals(Long.toString(diaryId), records.at("/diaries/0/id").asText());
        assertEquals(Long.toString(photoId), records.at("/lifeStages/0/mediaIds/0").asText());
        assertEquals(Long.toString(photoId), records.at("/knowledgeNotes/0/mediaIds/0").asText());
        assertEquals(photoPath, records.at("/photos/0/path").asText());
        assertEquals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(pngBytes())),
            records.at("/photos/0/sha256").asText());
        assertEquals("知识分类", records.at("/knowledgeCategories/0/name").asText());
    }

    @Test
    void previewCanBeConsumedOnceByItsOwnerAndLegacyUploadRemainsIdempotent() throws Exception {
        var owner = registerAndLogin(randomUsername(), "password123");
        var other = registerAndLogin(randomUsername(), "password123");
        createDiary(other, "2026-11-30", List.of());
        byte[] payload = export(other);
        String path = "/api/v1/imports/archive";
        var checked = mockMvc.perform(withCsrf(post(path + "/inspect").param("reuse", "true"), fetchCsrfToken())
                .session(owner).contentType("application/zip").content(payload))
            .andExpect(status().isOk()).andReturn();
        String key = objectMapper.readTree(checked.getResponse().getContentAsByteArray())
            .at("/data/confirmation").asText();
        mockMvc.perform(withCsrf(post(path + "/apply-inspected"), fetchCsrfToken()).session(other)
                .header("X-Archive-Confirmation", key))
            .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(post(path + "/apply-inspected"), fetchCsrfToken()).session(owner)
                .header("X-Archive-Confirmation", key))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.imported").value(true));
        mockMvc.perform(withCsrf(post(path + "/apply-inspected"), fetchCsrfToken()).session(owner)
                .header("X-Archive-Confirmation", key))
            .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(post(path), fetchCsrfToken()).session(owner)
                .header("X-Archive-Confirmation", key).contentType("application/zip").content(payload))
            .andExpect(status().isOk());
        assertEquals(1, archiveEntries(export(owner)).path("diaries").size());
    }

    @Test
    void restoresContentAndLinksOnceWithoutOverwritingExistingReviews() throws Exception {
        var source = registerAndLogin(randomUsername(), "password123");
        var target = registerAndLogin(randomUsername(), "password123");
        long photo = uploadPng(source);
        String oldPhotoId = Long.toString(photo);
        long stage = createRecord(source, "/api/v1/life-stages", Map.of("name", "大学", "startDate", "2023-09-01"));
        long category = createRecord(source, "/api/v1/knowledge/categories", Map.of("name", "数据库"));
        long note = createRecord(source, "/api/v1/knowledge/notes", Map.of(
            "categoryId", Long.toString(category), "title", "索引", "contentMarkdown", "查询计划",
            "mediaIds", List.of(oldPhotoId)
        ));
        long diary = createRecord(source, "/api/v1/diaries", Map.of("title", "期末回顾", "content", "复习",
            "recordDate", "2026-11-30", "stageId", Long.toString(stage), "mediaIds", List.of(oldPhotoId)));
        createRecord(source, "/api/v1/study-records", Map.of("title", "索引练习", "content", "做练习",
            "studyDate", "2026-11-30", "stageId", Long.toString(stage), "noteId", Long.toString(note)));
        long event = createRecord(source, "/api/v1/events", Map.of("title", "交作业", "eventDate", "2026-11-30"));
        var highlights = List.of(Map.of("type", "photo", "id", oldPhotoId),
            Map.of("type", "event", "id", Long.toString(event)), Map.of("type", "diary", "id", Long.toString(diary)));
        mockMvc.perform(jsonRequest(put("/api/v1/year-profiles/2026"), source,
                objectMapper.valueToTree(Map.of("title", "本年精选", "expectedVersion", 0, "highlights", highlights))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.highlights.length()").value(3));
        saveMonthReview(source, "源回顾");
        saveMonthReview(target, "目标账号原回顾");
        byte[] archive = export(source);
        String importPath = "/api/v1/imports/archive";

        var inspected = mockMvc.perform(withCsrf(post(importPath + "/inspect"), fetchCsrfToken()).session(target)
                .contentType("application/zip").content(archive))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.imported").value(false))
            .andExpect(jsonPath("$.data.counts.diaries").value(1))
            .andExpect(jsonPath("$.data.existingPeriods[0]").value("2026-11"))
            .andReturn();
        assertEquals(0, archiveEntries(export(target)).path("diaries").size());
        String confirmation = objectMapper.readTree(inspected.getResponse().getContentAsByteArray())
            .at("/data/confirmation").asText();
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(withCsrf(post(importPath), fetchCsrfToken()).session(target)
                    .contentType("application/zip").content(archive).header("X-Archive-Confirmation", confirmation))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.imported").value(true));
        }
        JsonNode restored = archiveEntries(export(target));
        assertEquals(1, restored.path("diaries").size());
        assertEquals(1, restored.path("photos").size());
        assertEquals("期末回顾", restored.at("/diaries/0/title").asText());
        String newPhotoId = restored.at("/photos/0/metadata/id").asText();
        assertFalse(oldPhotoId.equals(newPhotoId));
        assertEquals(newPhotoId, restored.at("/diaries/0/mediaIds/0").asText());
        assertEquals(newPhotoId, restored.at("/knowledgeNotes/0/mediaIds/0").asText());
        assertEquals(restored.at("/lifeStages/0/id"), restored.at("/diaries/0/stageId"));
        assertEquals(restored.at("/knowledgeNotes/0/id"), restored.at("/studyRecords/0/noteId"));
        assertEquals(archiveEntries(archive).at("/photos/0/sha256"), restored.at("/photos/0/sha256"));
        assertEquals("目标账号原回顾", restored.at("/monthProfiles/0/title").asText());
        assertEquals(newPhotoId, restored.at("/yearProfiles/0/highlights/0/id").asText());
        assertEquals(restored.at("/events/0/id"), restored.at("/yearProfiles/0/highlights/1/id"));
        assertEquals(restored.at("/diaries/0/id"), restored.at("/yearProfiles/0/highlights/2/id"));
    }

    private void saveMonthReview(MockHttpSession session, String title) throws Exception {
        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2026/11"), fetchCsrfToken()).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(Map.of("title", title))))
            .andExpect(status().isOk());
    }

    private byte[] export(MockHttpSession user) throws Exception {
        return mockMvc.perform(withCsrf(post(ARCHIVE), fetchCsrfToken()).session(user))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    private JsonNode archiveEntries(byte[] bytes) throws Exception {
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals("records.json")) return objectMapper.readTree(zip.readAllBytes());
            }
        }
        throw new AssertionError("没有找到资料清单");
    }

    private long createRecord(MockHttpSession owner, String path, Map<String, Object> payload) throws Exception {
        String response = mockMvc.perform(withCsrf(post(path), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(payload)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return idOf(response, "$.data.id");
    }
}
