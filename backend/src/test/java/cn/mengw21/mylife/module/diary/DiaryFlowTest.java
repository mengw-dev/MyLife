package cn.mengw21.mylife.module.diary;

import cn.mengw21.mylife.module.diary.entity.Diary;
import cn.mengw21.mylife.module.diary.mapper.DiaryMapper;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 日记全链路集成测试：CRUD + 照片关联 + 筛选 + 跨用户隔离 + 删除保护事件
 */
class DiaryFlowTest extends BaseIntegrationTest {

    @Test
    void monthlyWeatherUsesOnlyMatchingDiariesAndOmitsConflictingValues() throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        var other = registerAndLogin(randomUsername(), "pass12345");
        String month = "/api/v1/timeline/months/2026/11";
        String body = """
            {"title":"天气","content":"散步","recordDate":"2026-11-06","weatherCode":"%s"}
            """;
        for (String code : java.util.List.of("SUNNY", "SUNNY", "LIGHT_RAIN")) {
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken())
                    .session(owner).contentType(MediaType.APPLICATION_JSON).content(body.formatted(code)))
                .andExpect(status().isCreated());
            var result = mockMvc.perform(get(month).session(owner)).andExpect(status().isOk());
            if ("SUNNY".equals(code)) {
                result.andExpect(jsonPath("$.data.days[0].weatherCode").value("SUNNY"));
            } else {
                result.andExpect(jsonPath("$.data.days[0].weatherCode").doesNotExist());
            }
        }
        mockMvc.perform(get(month).session(other)).andExpect(jsonPath("$.data.days").isEmpty());
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken())
                .session(owner).contentType(MediaType.APPLICATION_JSON).content(body.formatted("UNKNOWN")))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("日记 CRUD + 照片关联 + 完整替换语义")
    void crudWithMedia() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        long mediaId = uploadPng(session);
        CsrfToken csrf = fetchCsrfToken();

        // 创建（带照片）
        String created = mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"今天的记录\",\"weatherCode\":\"LIGHT_RAIN\",\"content\":\"今天学习了 Spring Boot。\",\"recordDate\":\"2026-11-06\",\"mediaIds\":[" + mediaId + "]}"))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        long id = idOf(created, "$.data.id");

        // 详情：照片仍在
        mockMvc.perform(get("/api/v1/diaries/{id}", id).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.weatherCode").value("LIGHT_RAIN"))
            .andExpect(jsonPath("$.data.mediaIds[0]").value(String.valueOf(mediaId)));

        // 修改：照片清空；日期改为同一天的另一篇（同天多篇允许）
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(put("/api/v1/diaries/{id}", id), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":0,\"title\":\"今天的记录v2\",\"content\":\"更新后的正文\",\"recordDate\":\"2026-11-06\",\"mediaIds\":[]}"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/diaries/{id}", id).session(session))
            .andExpect(jsonPath("$.data.title").value("今天的记录v2"))
            .andExpect(jsonPath("$.data.weatherCode").doesNotExist())
            .andExpect(jsonPath("$.data.mediaIds").isEmpty());

        mockMvc.perform(withCsrf(put("/api/v1/diaries/{id}", id), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content(diaryJson("2026-11-07", java.util.List.of(mediaId))))
            .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(put("/api/v1/diaries/{id}", id), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content(withDiaryVersion(diaryJson("2026-11-07", java.util.List.of(mediaId)), 0)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(40902));
        mockMvc.perform(get("/api/v1/diaries/{id}", id).session(session))
            .andExpect(jsonPath("$.data.version").value(1))
            .andExpect(jsonPath("$.data.title").value("今天的记录v2"))
            .andExpect(jsonPath("$.data.recordDate").value("2026-11-06"))
            .andExpect(jsonPath("$.data.mediaIds").isEmpty());

        // 删除
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(delete("/api/v1/diaries/{id}", id), csrf).session(session))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/diaries/{id}", id).session(session))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("分页筛选：关键词 / 日期范围 / 阶段")
    void pageFilters() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();

        // 三个日记：不同日期和阶段
        long stageId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"大学\",\"startDate\":\"2020-01-01\"}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Java 学习\",\"content\":\"线程池\",\"recordDate\":\"2026-11-01\",\"stageId\":" + stageId + "}"))
            .andExpect(status().isCreated());
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"旅行日记\",\"content\":\"海边\",\"recordDate\":\"2026-11-10\"}"))
            .andExpect(status().isCreated());
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"周末\",\"content\":\"休息\",\"recordDate\":\"2026-12-01\"}"))
            .andExpect(status().isCreated());

        // 关键词 "线程池" → 1 条
        mockMvc.perform(get("/api/v1/diaries").session(session).param("keyword", "线程池"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1));

        // 日期范围 11-01~11-15 → 2 条
        mockMvc.perform(get("/api/v1/diaries").session(session)
                .param("from", "2026-11-01").param("to", "2026-11-15"))
            .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/v1/diaries").session(session).param("stageId", Long.toString(stageId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].title").value("Java 学习"));

        // ID 输出为字符串
        mockMvc.perform(get("/api/v1/diaries").session(session))
            .andExpect(jsonPath("$.data.records[0].id").isString());
    }

    @Test
    @DisplayName("跨用户访问他人日记 → 404；创建时引用他人阶段 → 404")
    void isolation() throws Exception {
        MockHttpSession owner = registerAndLogin(randomUsername(), "pass12345");
        MockHttpSession stranger = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();

        long stageId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                    .session(owner).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"私人阶段\",\"startDate\":\"2020-01-01\"}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");
        long diaryId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                    .session(owner).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"私人日记\",\"content\":\"正文\",\"recordDate\":\"2026-11-06\",\"stageId\":" + stageId + "}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        // 他人读取 → 404
        mockMvc.perform(get("/api/v1/diaries/{id}", diaryId).session(stranger))
            .andExpect(status().isNotFound());

        // 他人创建日记引用 owner 的阶段 → 404
        CsrfToken csrf2 = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf2)
                .session(stranger).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"越权\",\"content\":\"正文\",\"recordDate\":\"2026-11-06\",\"stageId\":" + stageId + "}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("阶段不存在"));
    }

    @Test
    @DisplayName("删除日记后：被引用照片保留，事件保留且 diaryId 置空")
    void deleteDiaryKeepsPhotosAndEvents() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();
        long mediaId = uploadPng(session);

        long diaryId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"日记\",\"content\":\"正文\",\"recordDate\":\"2026-11-06\",\"mediaIds\":[" + mediaId + "]}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");
        long eventId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"事件\",\"eventDate\":\"2026-11-06\",\"diaryId\":" + diaryId + "}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        mockMvc.perform(withCsrf(delete("/api/v1/diaries/{id}", diaryId), csrf).session(session))
            .andExpect(status().isOk());

        // 照片仍在（且此时可直接删除，说明引用已被解除）
        mockMvc.perform(get("/api/v1/media/{id}", mediaId).session(session))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", mediaId), csrf).session(session))
            .andExpect(status().isOk());

        // 事件保留且 diaryId 为空
        mockMvc.perform(get("/api/v1/events/{id}", eventId).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.diaryId").doesNotExist());
    }

    @Test
    void editorRefreshesUpdatedAtWithoutChangingCreatedAt() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        var payload = objectMapper.createObjectNode().put("title", "原始标题")
            .put("content", "正文").put("recordDate", "2026-11-23");
        long id = idOf(mockMvc.perform(jsonRequest(post("/api/v1/diaries"), session, payload))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.data.id");

        JsonNode before = diary(session, id);
        // 留出超过 DATETIME(3) 精度的时间间隔。
        Thread.sleep(25);
        mockMvc.perform(jsonRequest(put("/api/v1/diaries/{id}", id), session, payload.put("title", "新标题").put("expectedVersion", before.get("version").asLong())))
            .andExpect(status().isOk());

        JsonNode after = diary(session, id);
        assertThat(after.get("title").asText()).isEqualTo("新标题");
        assertThat(after.get("createdAt")).isEqualTo(before.get("createdAt"));
        assertThat(Instant.parse(after.get("updatedAt").asText())).isAfter(Instant.parse(before.get("updatedAt").asText()));
    }

    private JsonNode diary(MockHttpSession session, long id) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/diaries/{id}", id).session(session))
            .andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsByteArray()).get("data");
    }
}
