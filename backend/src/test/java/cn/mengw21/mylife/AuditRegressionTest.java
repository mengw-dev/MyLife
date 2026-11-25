package cn.mengw21.mylife;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuditRegressionTest extends BaseIntegrationTest {

    private static final String CATEGORIES = "/api/v1/knowledge/categories";

    @Test
    void passwordEncodingLimitReturns400AndKeepsExistingPassword() throws Exception {
        mockMvc.perform(get("/api/v1/auth/registration"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(true));

        String longPassword = "中".repeat(25);
        mockMvc.perform(json(post("/api/v1/auth/register"), null,
                objectMapper.createObjectNode().put("username", randomUsername()).put("password", longPassword)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40001));

        String password = "中".repeat(24);
        MockHttpSession session = registerAndLogin(randomUsername(), password);
        mockMvc.perform(json(put("/api/v1/auth/password"), session,
                objectMapper.createObjectNode().put("oldPassword", password).put("newPassword", longPassword)))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void editorRefreshesUpdatedAtWithoutChangingCreatedAt() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        var payload = objectMapper.createObjectNode().put("title", "原始标题")
            .put("content", "正文").put("recordDate", "2026-11-23");
        long id = idOf(mockMvc.perform(json(post("/api/v1/diaries"), session, payload))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.data.id");

        JsonNode before = diary(session, id);
        // 留出超过 DATETIME(3) 精度的时间间隔。
        Thread.sleep(25);
        mockMvc.perform(json(put("/api/v1/diaries/{id}", id), session, payload.put("title", "新标题")))
            .andExpect(status().isOk());

        JsonNode after = diary(session, id);
        assertThat(after.get("title").asText()).isEqualTo("新标题");
        assertThat(after.get("createdAt")).isEqualTo(before.get("createdAt"));
        assertThat(Instant.parse(after.get("updatedAt").asText())).isAfter(Instant.parse(before.get("updatedAt").asText()));
    }

    @Test
    void requestMappingPreservesClientErrorsAndPersistsMediaDescription() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        mockMvc.perform(withCsrf(multipart("/api/v1/media"), fetchCsrfToken()).session(session))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.fieldErrors[0].field").value("file"));
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken())
                .session(session).contentType(MediaType.TEXT_PLAIN).content("text"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.code").value(41501));
        mockMvc.perform(json(put("/api/v1/life-stages/order"), session,
                objectMapper.readTree("{\"items\":[null]}")))
            .andExpect(status().isBadRequest());

        var file = new MockMultipartFile("file", "photo.png", "image/png", pngBytes());
        var upload = withCsrf(multipart("/api/v1/media").file(file), fetchCsrfToken())
            .session(session).param("description", "  散步照片  ");
        long id = idOf(mockMvc.perform(upload).andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.description").value("散步照片"))
            .andReturn().getResponse().getContentAsString(), "$.data.id");
        mockMvc.perform(get("/api/v1/media/{id}", id).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").value("散步照片"));
    }

    @Test
    void categoryCreationAndSubtreeMovesUseTheSameDepthLimitAsReading() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        Long parent = null;
        long depthNineteen = 0;
        for (int depth = 1; depth <= 21; depth++) {
            parent = createCategory(session, "depth_" + depth, parent);
            if (depth == 19) {
                depthNineteen = parent;
            }
        }
        String deepestName = "$.data[0]" + ".children[0]".repeat(20) + ".name";
        mockMvc.perform(get(CATEGORIES).session(session))
            .andExpect(jsonPath(deepestName).value("depth_21"));
        mockMvc.perform(json(post(CATEGORIES), session, category("too_deep", parent)))
            .andExpect(status().isBadRequest());

        long root = createCategory(session, "moving", null);
        long child = createCategory(session, "child", root);
        createCategory(session, "grandchild", child);
        mockMvc.perform(json(put(CATEGORIES + "/{id}", root), session, category("moving", depthNineteen)))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get(CATEGORIES).session(session))
            .andExpect(jsonPath("$.data[1].name").value("moving"))
            .andExpect(jsonPath("$.data[1].children[0].name").value("child"));
    }

    @Test
    void concurrentReciprocalMovesCannotCreateACategoryCycle() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        long left = createCategory(session, "left", null);
        long right = createCategory(session, "right", null);
        var moveLeft = json(put(CATEGORIES + "/{id}", left), session, category("left", right));
        var moveRight = json(put(CATEGORIES + "/{id}", right), session, category("right", left));

        var start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> performAfterRelease(start, moveLeft));
            var second = workers.submit(() -> performAfterRelease(start, moveRight));
            start.countDown();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(200, 400);
        }
        mockMvc.perform(get(CATEGORIES).session(session))
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].children.length()").value(1));
    }

    private int performAfterRelease(CountDownLatch start, MockHttpServletRequestBuilder request) throws Exception {
        start.await();
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    private JsonNode diary(MockHttpSession session, long id) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/diaries/{id}", id).session(session))
            .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("data");
    }

    private long createCategory(MockHttpSession session, String name, Long parentId) throws Exception {
        return idOf(mockMvc.perform(json(post(CATEGORIES), session, category(name, parentId)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.data.id");
    }

    private JsonNode category(String name, Long parentId) {
        return objectMapper.createObjectNode().put("name", name).put("parentId", parentId);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, MockHttpSession session,
                                                JsonNode content) throws Exception {
        if (session != null) {
            builder.session(session);
        }
        return withCsrf(builder, fetchCsrfToken()).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsBytes(content));
    }
}
