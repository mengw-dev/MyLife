package cn.mengw21.mylife.module.diary;

import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DiaryCloudDraftFlowTest extends BaseIntegrationTest {

    @Test
    void resumesInSecondSessionRejectsStaleAutosaveAndPublishesOnce() throws Exception {
        String username = randomUsername();
        var desktop = registerAndLogin(username, "password123");
        var phone = login(username);
        var other = registerAndLogin(randomUsername(), "password123");
        var uuid = UUID.randomUUID().toString();
        var draft = "/api/v1/diary-drafts/new." + uuid;
        var fields = Map.of("title", "在电脑上开始", "content", "草稿正文", "weatherCode", "CLOUDY", "recordDate", "2026-12-10", "mediaIds", List.of());

        mockMvc.perform(json(put(draft), desktop, Map.of("expectedRevision", 0, "fields", fields)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.revision").value(1));
        mockMvc.perform(get(draft).session(phone)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.fields.title").value("在电脑上开始"))
            .andExpect(jsonPath("$.data.fields.weatherCode").value("CLOUDY"));
        mockMvc.perform(get(draft).session(other)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.revision").value(0));
        mockMvc.perform(get("/api/v1/diaries").session(desktop)).andExpect(jsonPath("$.data.total").value(0));

        var changed = Map.of("title", "从手机续写", "content", "新的正文", "recordDate", "2026-12-10", "mediaIds", List.of());
        mockMvc.perform(json(put(draft), phone, Map.of("expectedRevision", 1, "fields", changed)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.revision").value(2));
        mockMvc.perform(json(put(draft), desktop, Map.of("expectedRevision", 1, "fields", fields)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40907));

        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(json(post("/api/v1/diaries"), phone, changed)
                    .header("Idempotency-Key", uuid).header("X-Diary-Draft-Revision", 2))
                .andExpect(status().isCreated());
        }
        mockMvc.perform(get("/api/v1/diary-drafts").session(desktop))
            .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/v1/diaries").session(desktop)).andExpect(jsonPath("$.data.total").value(1));

        var sessions = mockMvc.perform(get("/api/v1/auth/sessions").session(phone))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(2)).andReturn();
        for (var item : objectMapper.readTree(sessions.getResponse().getContentAsByteArray()).path("data")) {
            assertFalse(desktop.getId().equals(item.path("key").asText()));
            assertFalse(item.has("sessionId"));
        }
        mockMvc.perform(withCsrf(delete("/api/v1/auth/sessions/others"), fetchCsrfToken()).session(phone))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").session(desktop)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me").session(phone)).andExpect(status().isOk());
    }

    @Test
    void editingDraftOnlyAcceptsAnExistingDiaryOfItsOwner() throws Exception {
        var owner = registerAndLogin(randomUsername(), "password123");
        var other = registerAndLogin(randomUsername(), "password123");
        long id = createDiary(owner, "2026-04-01", List.of());
        String draft = "/api/v1/diary-drafts/edit." + id;
        var request = Map.of("expectedRevision", 0, "fields", Map.of(
            "title", "草稿", "content", "片段", "recordDate", "2026-04-01", "baseVersion", 0, "mediaIds", List.of()
        ));
        mockMvc.perform(json(put(draft), other, request)).andExpect(status().isNotFound());
        mockMvc.perform(json(put(draft), owner, request)).andExpect(status().isOk());
    }

    @Test
    void monthVersionSurvivesClearingReview() throws Exception {
        var user = registerAndLogin(randomUsername(), "password123");
        String path = "/api/v1/month-profiles/2026/12";
        mockMvc.perform(json(put(path), user, Map.of("title", "电脑保存", "expectedVersion", 0)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        mockMvc.perform(json(put(path), user, Map.of("title", "手机旧输入", "expectedVersion", 0)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40908));
        mockMvc.perform(json(put(path), user, Map.of("title", "", "expectedVersion", 1)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(2));
        mockMvc.perform(get(path).session(user)).andExpect(jsonPath("$.data.version").value(2));
        mockMvc.perform(json(put(path), user, Map.of("title", "已删除的回顾", "expectedVersion", 1)))
            .andExpect(status().isConflict());
    }

    @Test
    void yearVersionSurvivesDeletionAndProtectsTheNewReview() throws Exception {
        var user = registerAndLogin(randomUsername(), "password123");
        String path = "/api/v1/year-profiles/2026";
        mockMvc.perform(get(path).session(user)).andExpect(jsonPath("$.data.version").value(0));
        mockMvc.perform(json(put(path), user, Map.of("title", "年度回顾", "expectedVersion", 0)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        mockMvc.perform(withCsrf(delete(path).param("expectedVersion", "1"), fetchCsrfToken()).session(user))
            .andExpect(status().isOk());
        mockMvc.perform(get(path).session(user)).andExpect(jsonPath("$.data.version").value(2));
        mockMvc.perform(json(put(path), user, Map.of("title", "已被删除", "expectedVersion", 1)))
            .andExpect(status().isConflict());
        mockMvc.perform(json(put(path), user, Map.of("title", "新的年度回顾", "expectedVersion", 2)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(3));
        mockMvc.perform(withCsrf(delete(path).param("expectedVersion", "1"), fetchCsrfToken()).session(user))
            .andExpect(status().isConflict());
    }

    @Test
    void activeDiaryAndNoteDraftsKeepTheirPhotosUntilDiscarded() throws Exception {
        var user = registerAndLogin(randomUsername(), "password123");
        long photo = uploadPng(user);
        String photoPath = "/api/v1/media/" + photo;
        String diary = "/api/v1/diary-drafts/new." + UUID.randomUUID();
        String note = "/api/v1/knowledge/note-drafts/new." + UUID.randomUUID();
        var diaryFields = Map.of("title", "草稿", "content", "片段", "recordDate", "2026-04-01", "mediaIds", List.of(photo));
        var noteFields = Map.of("title", "随笔", "contentMarkdown", "内容", "mediaIds", List.of(photo));
        mockMvc.perform(json(put(diary), user, Map.of("expectedRevision", 0, "fields", diaryFields)))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete(photoPath), fetchCsrfToken()).session(user)).andExpect(status().isConflict());
        mockMvc.perform(json(put(note), user, Map.of("expectedRevision", 0, "fields", noteFields)))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete(diary).param("expectedRevision", "1"), fetchCsrfToken()).session(user))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete(photoPath), fetchCsrfToken()).session(user)).andExpect(status().isConflict());
        mockMvc.perform(withCsrf(delete(note).param("expectedRevision", "1"), fetchCsrfToken()).session(user))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete(photoPath), fetchCsrfToken()).session(user)).andExpect(status().isOk());
    }

    private MockHttpSession login(String username) throws Exception {
        return (MockHttpSession) mockMvc.perform(withCsrf(post("/api/v1/auth/login"), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "password123"))))
            .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, MockHttpSession session, Object payload)
        throws Exception {
        return withCsrf(request, fetchCsrfToken()).session(session).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsBytes(payload));
    }
}
