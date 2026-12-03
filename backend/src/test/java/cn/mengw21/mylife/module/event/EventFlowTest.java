package cn.mengw21.mylife.module.event;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EventFlowTest extends BaseIntegrationTest {

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("事件 CRUD + 日记关联 + 照片")
    void crudWithDiaryLink() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();
        long mediaId = uploadPng(session);

        long diaryId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"日记\",\"content\":\"正文\",\"recordDate\":\"2026-11-06\"}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        long id = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "title": "完成 MyLife 基础设计",
                          "eventDate": "2026-11-06",
                          "description": "完成设计",
                          "diaryId": %d,
                          "mediaIds": [%d, %d]
                        }
                        """.formatted(diaryId, mediaId, mediaId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        mockMvc.perform(get("/api/v1/events/{id}", id).session(session))
            .andExpect(jsonPath("$.data.diaryId").value(String.valueOf(diaryId)))
            .andExpect(jsonPath("$.data.mediaIds.length()").value(1))
            .andExpect(jsonPath("$.data.mediaIds[0]").value(String.valueOf(mediaId)));

        long replacementMediaId = uploadPng(session);
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(put("/api/v1/events/{id}", id), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"expectedVersion":0,"title":"完成设计v2","eventDate":"2026-11-06","diaryId":null,"mediaIds":[%d]}
                    """.formatted(replacementMediaId)))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/events/{id}", id).session(session))
            .andExpect(jsonPath("$.data.title").value("完成设计v2"))
            .andExpect(jsonPath("$.data.description").doesNotExist())
            .andExpect(jsonPath("$.data.diaryId").doesNotExist())
            .andExpect(jsonPath("$.data.mediaIds.length()").value(1))
            .andExpect(jsonPath("$.data.mediaIds[0]").value(Long.toString(replacementMediaId)));

        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", replacementMediaId), csrf).session(session))
            .andExpect(status().isConflict());
        mockMvc.perform(withCsrf(delete("/api/v1/events/{id}", id), csrf).session(session))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", replacementMediaId), csrf).session(session))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("事件拒绝关联他人的阶段、日记或照片，并隔离跨用户读写")
    void crossUserGuard() throws Exception {
        MockHttpSession owner = registerAndLogin(randomUsername(), "pass12345");
        MockHttpSession stranger = registerAndLogin(randomUsername(), "pass12345");
        long mediaId = uploadPng(owner);
        CsrfToken csrf = fetchCsrfToken();

        long diaryId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                    .session(owner).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"私人日记\",\"content\":\"正文\",\"recordDate\":\"2026-11-06\"}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        long stageId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                    .session(owner).contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"name":"私人阶段","startDate":"2020-01-01"}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                .session(stranger).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"陌生人的事件","eventDate":"2026-11-06","diaryId":%d}
                    """.formatted(diaryId)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("日记不存在"));

        String eventRequest = """
            {"title":"私人事件","eventDate":"2026-11-06"}
            """;
        long eventId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                    .session(owner).contentType(MediaType.APPLICATION_JSON)
                    .content(eventRequest))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.data.id");
        mockMvc.perform(get("/api/v1/events/{id}", eventId).session(stranger))
            .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(put("/api/v1/events/{id}", eventId), csrf)
                .session(stranger).contentType(MediaType.APPLICATION_JSON).content(eventRequest))
            .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(delete("/api/v1/events/{id}", eventId), csrf).session(stranger))
            .andExpect(status().isNotFound());

        long strangerEventId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                    .session(stranger).contentType(MediaType.APPLICATION_JSON)
                    .content(eventRequest))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.data.id");
        mockMvc.perform(withCsrf(put("/api/v1/events/{id}", strangerEventId), csrf)
                .session(stranger).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"expectedVersion":0,"title":"非法阶段","eventDate":"2026-11-06","stageId":%d}
                    """.formatted(stageId)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("阶段不存在"));
        mockMvc.perform(withCsrf(put("/api/v1/events/{id}", strangerEventId), csrf)
                .session(stranger).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"expectedVersion":0,"title":"非法照片","eventDate":"2026-11-06","mediaIds":[%d]}
                    """.formatted(mediaId)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("照片不存在"));
        mockMvc.perform(get("/api/v1/events/{id}", strangerEventId).session(stranger))
            .andExpect(jsonPath("$.data.title").value("私人事件"))
            .andExpect(jsonPath("$.data.mediaIds.length()").value(0));
    }

    @Test
    @DisplayName("回滚创建事件时同时回滚照片关联和时间线日汇总")
    void eventCreationRollsBackWithMediaLinksAndDailySummary() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        long userId = currentUserId(session);
        long mediaId = uploadPng(session);
        CsrfToken csrf = fetchCsrfToken();
        String request = """
            {"title":"随后回滚的事件","eventDate":"2026-11-06","mediaIds":[%d]}
            """.formatted(mediaId);
        String countEvents = "SELECT COUNT(*) FROM important_event WHERE user_id = ?";
        String countLinks = "SELECT COUNT(*) FROM event_media WHERE media_id = ?";
        String countSummaries = "SELECT COUNT(*) FROM timeline_daily_summary WHERE user_id = ?";

        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            assertDoesNotThrow(() -> mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated()));
            assertEquals(1L, jdbc.queryForObject(countEvents, Long.class, userId));
            assertEquals(1L, jdbc.queryForObject(countLinks, Long.class, mediaId));
            assertEquals(1L, jdbc.queryForObject(countSummaries, Long.class, userId));
            transaction.setRollbackOnly();
        });

        assertEquals(0L, jdbc.queryForObject(countEvents, Long.class, userId));
        assertEquals(0L, jdbc.queryForObject(countLinks, Long.class, mediaId));
        assertEquals(0L, jdbc.queryForObject(countSummaries, Long.class, userId));
        mockMvc.perform(get("/api/v1/media/{id}", mediaId).session(session))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("事件分页：日期范围 / 阶段筛选")
    void pageFilters() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();

        long stageId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"大学\",\"startDate\":\"2020-01-01\"}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"毕业","eventDate":"2026-06-30","stageId":%d}
                    """.formatted(stageId)))
            .andExpect(status().isCreated());
        mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"入职\",\"eventDate\":\"2026-09-01\"}"))
            .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/events").session(session).param("from", "2026-06-01").param("to", "2026-07-31"))
            .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/v1/events").session(session).param("stageId", String.valueOf(stageId)))
            .andExpect(jsonPath("$.data.total").value(1));
    }
}
