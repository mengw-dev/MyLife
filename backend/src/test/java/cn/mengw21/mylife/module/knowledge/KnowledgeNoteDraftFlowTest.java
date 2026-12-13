package cn.mengw21.mylife.module.knowledge;

import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KnowledgeNoteDraftFlowTest extends BaseIntegrationTest {
    @Test
    void resumesPrivateNoteDraftAndReplaysPublicationWithoutDuplicatingTheNote() throws Exception {
        String username = randomUsername();
        var desktop = registerAndLogin(username, "password123");
        var login = mockMvc.perform(json(post("/api/v1/auth/login"), null, new LoginRequest(username, "password123")))
            .andExpect(status().isOk()).andReturn();
        var phone = (MockHttpSession) login.getRequest().getSession(false);
        var outsider = registerAndLogin(randomUsername(), "password123");
        String category = Long.toString(idOf(mockMvc.perform(json(post("/api/v1/knowledge/categories"), desktop,
                Map.of("name", "草稿分类"))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),
            "$.data.id"));
        String key = "new." + UUID.randomUUID();
        String draftPath = "/api/v1/knowledge/note-drafts/" + key;
        var original = Map.of("title", "电脑笔记", "contentMarkdown", "未发布", "categoryId", category, "mediaIds", List.of());
        var continued = Map.of("title", "手机续写", "contentMarkdown", "继续记录", "categoryId", category, "mediaIds", List.of());

        mockMvc.perform(json(put(draftPath), desktop, Map.of("expectedRevision", 0, "fields", original)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.revision").value(1));
        mockMvc.perform(get(draftPath).session(phone)).andExpect(jsonPath("$.data.fields.title").value("电脑笔记"));
        mockMvc.perform(get(draftPath).session(outsider)).andExpect(jsonPath("$.data.revision").value(0));
        mockMvc.perform(get("/api/v1/knowledge/notes").session(phone)).andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(json(put(draftPath), phone, Map.of("expectedRevision", 1, "fields", continued)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.revision").value(2));
        mockMvc.perform(json(put(draftPath), desktop, Map.of("expectedRevision", 1, "fields", original)))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40907));

        mockMvc.perform(get("/api/v1/knowledge/note-drafts").session(desktop))
            .andExpect(jsonPath("$.data[0].title").value("手机续写"));
        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(json(post("/api/v1/knowledge/notes"), phone, continued)
                    .header("X-Note-Draft-Key", key).header("X-Note-Draft-Revision", 2))
                .andExpect(status().isCreated());
        }
        mockMvc.perform(json(post("/api/v1/knowledge/notes"), desktop, original)
                .header("X-Note-Draft-Key", key).header("X-Note-Draft-Revision", 2))
            .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/knowledge/notes").session(phone)).andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/v1/knowledge/note-drafts").session(desktop))
            .andExpect(jsonPath("$.data.length()").value(0));

        var published = mockMvc.perform(get("/api/v1/knowledge/notes").session(phone)).andReturn();
        long id = idOf(published.getResponse().getContentAsString(), "$.data.records[0].id");
        mockMvc.perform(withCsrf(delete("/api/v1/knowledge/notes/{id}", id), fetchCsrfToken()).session(desktop))
            .andExpect(status().isOk());
        mockMvc.perform(json(post("/api/v1/knowledge/notes"), phone, continued)
                .header("X-Note-Draft-Key", key).header("X-Note-Draft-Revision", 2))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/knowledge/notes").session(phone)).andExpect(jsonPath("$.data.total").value(0));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, MockHttpSession session, Object payload)
        throws Exception {
        if (session != null) request.session(session);
        return withCsrf(request, fetchCsrfToken()).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsBytes(payload));
    }
}
