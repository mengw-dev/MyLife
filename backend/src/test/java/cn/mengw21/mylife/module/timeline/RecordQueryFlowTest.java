package cn.mengw21.mylife.module.timeline;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 记录库、全局搜索与关键词匹配行为。 */
class RecordQueryFlowTest extends BaseIntegrationTest {

    private static final String TIMELINE = "/api/v1/timeline";

    @Test
    void searchRequiresKeywordAndReturnsAllowedMethod() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        mockMvc.perform(get("/api/v1/search").session(session))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40001))
            .andExpect(jsonPath("$.data.fieldErrors[0].field").value("q"));
        mockMvc.perform(withCsrf(post("/api/v1/search"), fetchCsrfToken()).session(session).param("q", "测试"))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(header().string(HttpHeaders.ALLOW, containsString("GET")))
            .andExpect(jsonPath("$.code").value(40501));
    }

    @Test
    void libraryPagesAreOrderedScopedAndMatchLiteralText() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        createDiary(other, "2025-01-01", List.of());
        createDiary(owner, "2024-01-01", List.of());
        createDiary(owner, "2024-02-01", List.of());
        mockMvc.perform(get(TIMELINE + "/records?pageSize=1&page=2").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
            .andExpect(jsonPath("$.data.records[0].date").value("2024-01-01"));
        mockMvc.perform(get(TIMELINE + "/records").param("q", "%_").session(owner))
            .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get(TIMELINE + "/records?types=event").session(owner)).andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get(TIMELINE + "/records?types=invalid").session(owner)).andExpect(status().isBadRequest());
        mockMvc.perform(get(TIMELINE + "/records")).andExpect(status().isUnauthorized());
    }

    @Test
    void calendarUsesFilteredLibraryOrderAndNeverIncludesAnotherOwner() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        createDiary(other, "2024-02-28", List.of());
        createDiary(owner, "2023-12-31", List.of());
        createDiary(owner, "2024-02-29", List.of());
        createDiary(owner, "2024-02-29", List.of());
        createDiary(owner, "2025-01-01", List.of());
        String calendar = TIMELINE + "/records/calendar?date=2024-02-01";
        mockMvc.perform(get(calendar).session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].date").value("2024-02-29"))
            .andExpect(jsonPath("$.data[0].type").value("diary"));
        mockMvc.perform(get(calendar).param("types", "study").session(owner))
            .andExpect(jsonPath("$.data.length()").value(0));
        String position = TIMELINE + "/records/position";
        mockMvc.perform(get(position).param("date", "2024-02-29").session(owner))
            .andExpect(jsonPath("$.data.offset").value(1))
            .andExpect(jsonPath("$.data.count").value(2))
            .andExpect(jsonPath("$.data.previousDate").value("2023-12-31"))
            .andExpect(jsonPath("$.data.nextDate").value("2025-01-01"));
        mockMvc.perform(get(position).param("date", "2024-02-28").session(owner))
            .andExpect(jsonPath("$.data.count").value(0))
            .andExpect(jsonPath("$.data.nextDate").value("2024-02-29"));
        mockMvc.perform(get(position).param("date", "2024-02-29").param("q", "%_").session(owner))
            .andExpect(jsonPath("$.data.offset").value(0))
            .andExpect(jsonPath("$.data.count").value(0));
        mockMvc.perform(get(position).param("date", "2024-02-30").session(owner)).andExpect(status().isBadRequest());
        mockMvc.perform(get(calendar)).andExpect(status().isUnauthorized());
    }

    @Test
    void libraryMergesSameDayCandidatesAndSearchKeepsTheFirstMatchingField() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        String date = "2025-03-15";
        long firstDiary = createDiary(owner, date, List.of());
        long secondDiary = createDiary(owner, date, List.of());
        var csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/events"), csrf)
                .session(owner).contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"eventDate":"2025-03-15","title":"标题命中%_","description":"正文也命中%_"}
                    """))
            .andExpect(status().isCreated());

        mockMvc.perform(get(TIMELINE + "/records").session(owner).param("pageSize", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(3))
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(secondDiary)));
        mockMvc.perform(get(TIMELINE + "/records").session(owner).param("page", "2").param("pageSize", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(firstDiary)));
        mockMvc.perform(get(TIMELINE + "/records").session(owner).param("page", "3").param("pageSize", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.records[0].type").value("event"));
        mockMvc.perform(get("/api/v1/search").session(owner).param("q", "命中%_"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].snippet").value("标题命中%_"));
    }

    @Test
    void diaryFiltersTreatTypedSymbolsLiterally() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        createDiary(session, "2024-01-01", List.of());
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken())
                .session(session).contentType(MediaType.APPLICATION_JSON).content("""
                    {"title":"阅读进度","content":"完成 50%_目标","recordDate":"2024-01-02"}
                    """))
            .andExpect(status().isCreated());
        for (String term : List.of("%", "_", "  50%_  ")) {
            mockMvc.perform(get("/api/v1/diaries").session(session).param("keyword", term))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].title").value("阅读进度"));
        }
        for (String path : List.of("/api/v1/search", TIMELINE + "/records")) {
            mockMvc.perform(get(path).session(session).param("q", "度 完成"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        }
    }

    @Test
    void searchFindsNoteBodyAndStudyQuestionsWithoutLeakingOtherUsers() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        var csrf = fetchCsrfToken();
        var category = mockMvc.perform(withCsrf(post("/api/v1/knowledge/categories"), csrf)
                .session(owner).contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"搜索类别"}
                    """))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long categoryId = idOf(category, "$.data.id");
        mockMvc.perform(withCsrf(post("/api/v1/knowledge/notes"), csrf)
                .session(owner).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of(
                    "title", "知识片段", "categoryId", categoryId,
                    "contentMarkdown", "前文".repeat(120) + "片段%_命中"))))
            .andExpect(status().isCreated());

        String study = """
            {"content":"实践","questions":"怎样查找片段%_命中？","studyDate":"2026-03-16"}
            """;
        for (var session : List.of(owner, other)) {
            mockMvc.perform(withCsrf(post("/api/v1/study-records"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON).content(study))
                .andExpect(status().isCreated());
        }

        for (String path : List.of("/api/v1/study-records", "/api/v1/knowledge/notes")) {
            mockMvc.perform(get(path).session(owner).param("keyword", "  片段%_  "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
            mockMvc.perform(get(path).session(owner).param("keyword", "片段__"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        }
        mockMvc.perform(get("/api/v1/search").param("q", "%_").session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/v1/search").param("q", "片段%_").param("types", "note").session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].snippet",
                org.hamcrest.Matchers.containsString("片段%_命中")));
        mockMvc.perform(get(TIMELINE + "/records").param("q", "片段%_").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/v1/search").param("q", "").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/v1/search").param("q", " ").param("types", "note").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].snippet", org.hamcrest.Matchers.startsWith("前文")));
        mockMvc.perform(get("/api/v1/search").param("q", "片段").param("types", "").session(owner))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/search").param("q", "片段")).andExpect(status().isUnauthorized());
    }
}
