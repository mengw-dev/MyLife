package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;

import java.nio.charset.StandardCharsets;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 文字导出的鉴权、数据归属和响应契约。 */
class TextExportFlowTest extends BaseIntegrationTest {

    @Test
    void searchAndExportUseTheSameBeijingDay(@Autowired JdbcTemplate jdbc) throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        long category = createCategory(owner, "夜记", null);
        createNote(owner, category, "跨日笔记");
        long photo = uploadBytes(owner, pngBytes(), "跨日照片.png");
        jdbc.update("UPDATE knowledge_note SET created_at = '2026-12-24 16:00:00' WHERE category_id = ?", category);
        jdbc.update("UPDATE media_file SET created_at = '2026-12-24 16:00:00' WHERE id = ?", photo);

        for (String day : List.of("2026-12-24", "2026-12-25")) {
            boolean matches = day.equals("2026-12-25");
            mockMvc.perform(get("/api/v1/search").session(owner).param("q", "跨日")
                    .param("from", day).param("to", day))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(matches ? 2 : 0));
            var response = mockMvc.perform(withCsrf(post("/api/v1/exports"), fetchCsrfToken()).session(owner)
                    .contentType(MediaType.APPLICATION_JSON).content("""
                        {"format":"markdown","include":["knowledge"],"from":"%s","to":"%s"}
                        """.formatted(day, day)))
                .andExpect(status().isOk()).andReturn().getResponse();
            org.junit.jupiter.api.Assertions.assertEquals(matches,
                response.getContentAsString(StandardCharsets.UTF_8).contains("跨日笔记"));
        }
    }

    @Test
    void exportIsAnAuthenticatedFileAndContainsOnlyCurrentUsersData() throws Exception {
        var first = registerAndLogin(randomUsername(), "a-long-test-password");
        var second = registerAndLogin(randomUsername(), "another-test-password");
        long own = createDiary(first, "2024-01-01", List.of());
        createDiary(second, "2024-01-01", List.of());
        mockMvc.perform(withCsrf(post("/api/v1/exports"), fetchCsrfToken()).session(first)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"format\":\"json\",\"include\":[\"diaries\",\"studyRecords\",\"events\",\"yearProfiles\"]}"))
            .andExpect(status().isOk()).andExpect(header().exists("Content-Disposition"))
            .andExpect(jsonPath("$.schemaVersion").value(1))
            .andExpect(jsonPath("$.diaries", hasSize(1)))
            .andExpect(jsonPath("$.diaries[0].id").value(Long.toString(own)))
            .andExpect(jsonPath("$.studyRecords", hasSize(0)))
            .andExpect(jsonPath("$.limitations", hasSize(1)))
            .andExpect(jsonPath("$.code").doesNotExist());
        mockMvc.perform(withCsrf(post("/api/v1/exports"), fetchCsrfToken()).session(first)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"format\":\"json\",\"include\":[\"diaries\"],\"from\":\"2024-02-01\",\"to\":\"2024-01-01\"}"))
            .andExpect(status().isBadRequest()).andExpect(header().doesNotExist("Content-Disposition"));
    }

    @Test
    void scopedMarkdownUsesInclusiveDatesAndIncludesDescendantCategories() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        long parent = createCategory(owner, "课程", null);
        long child = createCategory(owner, "Java", parent);
        long sibling = createCategory(owner, "独立", null);
        long foreign = createCategory(other, "另一个账号", null);
        createNote(owner, child, "子分类笔记");
        createNote(owner, sibling, "外部分类笔记");
        createNote(other, foreign, "其它账号笔记");
        createDiary(owner, "2024-01-01", List.of());
        createDiary(owner, "2023-12-31", List.of());

        var response = mockMvc.perform(withCsrf(post("/api/v1/exports"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"format":"markdown","include":["knowledge"],"categoryId":"%s"}
                    """.formatted(parent)))
            .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/markdown"))
            .andExpect(header().string("Cache-Control", "no-store")).andReturn().getResponse();
        String markdown = response.getContentAsString(StandardCharsets.UTF_8);
        assertTrue(response.getHeader("Content-Disposition").contains(".md"));
        assertTrue(markdown.contains("## 知识笔记"));
        assertTrue(markdown.contains("子分类笔记"));
        assertTrue(markdown.contains("笔记正文"));
        assertFalse(markdown.contains("外部分类笔记"));
        assertFalse(markdown.contains("其它账号笔记"));

        mockMvc.perform(withCsrf(post("/api/v1/exports"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"format":"json","include":["diaries","knowledge"],"from":"2024-01-01","to":"2024-01-01"}
                    """))
            .andExpect(status().isOk()).andExpect(jsonPath("$.diaries", hasSize(1)))
            .andExpect(jsonPath("$.diaries[0].recordDate").value("2024-01-01"))
            .andExpect(jsonPath("$.knowledge", hasSize(0)));
        mockMvc.perform(withCsrf(post("/api/v1/exports"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"format":"json","include":["knowledge"],"categoryId":"%s"}
                    """.formatted(foreign)))
            .andExpect(status().isNotFound());
    }

    @Test
    void monthlyTextUsesInclusiveMonthsAndDoesNotMixAccounts() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "another-test-password");
        for (var session : List.of(owner, other)) {
            for (int month : List.of(10, 11, 12)) {
                mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2026/{month}", month), fetchCsrfToken())
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"十一月散步\",\"summary\":\"河畔\",\"expectedVersion\":0}"))
                    .andExpect(status().isOk());
            }
        }
        String template = """
            {"format":"%s","include":["monthProfiles"],"from":"2026-11-25","to":"2026-11-26"}
            """;
        mockMvc.perform(withCsrf(post("/api/v1/exports"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(template.formatted("json")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.monthProfiles", hasSize(1)))
            .andExpect(jsonPath("$.monthProfiles[0].month").value(11));
        String text = mockMvc.perform(withCsrf(post("/api/v1/exports"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(template.formatted("markdown")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(text.contains("2026-11 · 十一月散步"));
        assertTrue(text.contains("河畔"));
        assertFalse(text.contains("2026-10 ·"));
    }

    private long createCategory(MockHttpSession session, String name, Long parentId) throws Exception {
        var body = objectMapper.createObjectNode().put("name", name);
        if (parentId != null) {
            body.put("parentId", parentId.toString());
        }
        String response = mockMvc.perform(withCsrf(post("/api/v1/knowledge/categories"), fetchCsrfToken()).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return idOf(response, "$.data.id");
    }

    private void createNote(MockHttpSession session, long categoryId, String title) throws Exception {
        var body = objectMapper.createObjectNode().put("title", title)
            .put("categoryId", Long.toString(categoryId)).put("contentMarkdown", "# 笔记正文");
        mockMvc.perform(withCsrf(post("/api/v1/knowledge/notes"), fetchCsrfToken()).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
            .andExpect(status().isCreated());
    }
}
