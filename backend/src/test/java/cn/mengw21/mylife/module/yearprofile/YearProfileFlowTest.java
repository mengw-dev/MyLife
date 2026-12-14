package cn.mengw21.mylife.module.yearprofile;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 年度资料集成测试：upsert / 列表 / 删除（user_id + year 唯一）
 */
class YearProfileFlowTest extends BaseIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void savingVisiblePicksPreservesArchivedPositionUntilRestoreOrPurge() throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        long first = createDiary(owner, "2025-05-01", List.of());
        long second = createDiary(owner, "2025-05-02", List.of());
        String review = "/api/v1/year-profiles/2025";
        String diary = "/api/v1/diaries/" + first;
        String selection = """
            {"title":"春天","highlights":[{"type":"diary","id":%d},{"type":"diary","id":%d}]}
            """.formatted(first, second);
        mockMvc.perform(withCsrf(put(review), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(selection))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        mockMvc.perform(withCsrf(delete(diary), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        mockMvc.perform(get(review).session(owner))
            .andExpect(jsonPath("$.data.highlights.length()").value(1))
            .andExpect(jsonPath("$.data.highlights[0].id").value(Long.toString(second)))
            .andExpect(jsonPath("$.data.version").value(2));
        String edit = """
            {"title":"重读春天","expectedVersion":2,"highlights":[{"type":"diary","id":%d}]}
            """.formatted(second);
        mockMvc.perform(withCsrf(put(review), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(edit))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(3));
        mockMvc.perform(withCsrf(post(onlyArchive(owner) + "/restore"), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        mockMvc.perform(get(review).session(owner))
            .andExpect(jsonPath("$.data.title").value("重读春天"))
            .andExpect(jsonPath("$.data.highlights[0].id").value(Long.toString(first)))
            .andExpect(jsonPath("$.data.highlights[1].id").value(Long.toString(second)))
            .andExpect(jsonPath("$.data.version").value(4));
        mockMvc.perform(withCsrf(put(review), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":3,\"highlights\":[]}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40908));
        mockMvc.perform(withCsrf(delete(diary), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete(onlyArchive(owner)), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("""
            SELECT COUNT(*) FROM year_profile_highlight h JOIN year_profile p ON p.id = h.year_profile_id
            WHERE p.user_id = ? AND h.record_type = 'diary' AND h.record_id = ?
            """, Long.class, currentUserId(owner), first)).isZero();
    }

    private String onlyArchive(MockHttpSession owner) throws Exception {
        String path = "/api/v1/deleted-records";
        var response = mockMvc.perform(get(path).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1)).andReturn();
        return path + "/" + idOf(response.getResponse().getContentAsString(), "$.data.records[0].id");
    }

    @Test
    @DisplayName("同年版本匹配时更新一行，重放旧版本不覆盖")
    void upsertUpdatesOneYearAndRejectsAStaleReplay() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();

        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2026"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"技术探索与成长\",\"summary\":\"这一年开始系统学习 Java。\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.year").value(2026))
            .andExpect(jsonPath("$.data.id").isString());

        // 首次创建后版本为 1；相同的修改请求重放时已经过期。
        csrf = fetchCsrfToken();
        String update = """
            {"title":"技术探索","summary":"更新简介","expectedVersion":1}
            """;
        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2026"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON).content(update))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.version").value(2));
        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2026"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON).content(update))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(40908));

        mockMvc.perform(get("/api/v1/year-profiles").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].title").value("技术探索"));
    }

    @Test
    @DisplayName("列表按年份倒序；删除保留版本，拒绝旧请求重放")
    void listDescendingAndRejectStaleDelete() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();

        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2024"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"2024 年\"}"))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2026"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"2026 年\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/year-profiles").session(session))
            .andExpect(jsonPath("$.data[0].year").value(2026))
            .andExpect(jsonPath("$.data[1].year").value(2024));

        // 删除后的版本仍保留，旧请求重放不再匹配。
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(delete("/api/v1/year-profiles/2026"), csrf)
                .session(session).param("expectedVersion", "1"))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete("/api/v1/year-profiles/2026"), csrf)
                .session(session).param("expectedVersion", "1"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(40908));
        mockMvc.perform(withCsrf(delete("/api/v1/year-profiles/1999"), csrf).session(session))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/year-profiles").session(session))
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].year").value(2024));
    }

    @Test
    @DisplayName("年份参数越界 → 400")
    void invalidYear() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/999"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"远古\"}"))
            .andExpect(status().isBadRequest());
    }
}
