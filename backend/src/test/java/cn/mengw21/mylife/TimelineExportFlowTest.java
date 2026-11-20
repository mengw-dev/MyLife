package cn.mengw21.mylife;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TimelineExportFlowTest extends BaseIntegrationTest {
    private static final String TIMELINE = "/api/v1/timeline";
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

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
        mockMvc.perform(get("/api/v1/search").param("q", " ").session(owner)).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/search").param("q", "片段").param("types", "").session(owner))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/search").param("q", "片段")).andExpect(status().isUnauthorized());
    }

    @Test
    void crossYearEditMovesSearchAndTimelineAndRollsBackFailedPhotoReplacement() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        long originalPhoto = uploadPng(session);
        long newPhoto = uploadPng(session);
        long id = createDiary(session, "2024-12-31", List.of(originalPhoto));
        String update = diaryJson("2025-01-01", List.of(newPhoto));

        // Force the failure after the record UPDATE and after deletion of the old association.
        jdbc.execute("""
            CREATE TRIGGER reject_diary_photo_for_test BEFORE INSERT ON diary_media FOR EACH ROW
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'simulated association failure'
            """);
        try {
            mockMvc.perform(withCsrf(put("/api/v1/diaries/{id}", id), fetchCsrfToken()).session(session)
                    .contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isInternalServerError());
        } finally {
            jdbc.execute("DROP TRIGGER reject_diary_photo_for_test");
        }
        mockMvc.perform(get("/api/v1/diaries/{id}", id).session(session))
            .andExpect(jsonPath("$.data.recordDate").value("2024-12-31"))
            .andExpect(jsonPath("$.data.mediaIds[0]").value(Long.toString(originalPhoto)));

        mockMvc.perform(withCsrf(put("/api/v1/diaries/{id}", id), fetchCsrfToken()).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(update))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/days/2024-12-31").session(session))
            .andExpect(jsonPath("$.data.counts.diaryCount").value(0));
        mockMvc.perform(get(TIMELINE + "/years/2024").session(session))
            .andExpect(jsonPath("$.data.months[11].diaryCount").value(0));
        mockMvc.perform(get(TIMELINE + "/years/2025").session(session))
            .andExpect(jsonPath("$.data.months[0].diaryCount").value(1))
            .andExpect(jsonPath("$.data.months[0].preview.coverMediaId").value(Long.toString(newPhoto)));
        mockMvc.perform(get("/api/v1/search").param("q", "日记标题").session(session))
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(id)))
            .andExpect(jsonPath("$.data.records[0].date").value("2025-01-01"));
        mockMvc.perform(get("/api/v1/diaries/{id}", id).session(session))
            .andExpect(jsonPath("$.data.mediaIds", hasSize(1)))
            .andExpect(jsonPath("$.data.mediaIds[0]").value(Long.toString(newPhoto)));
        mockMvc.perform(get("/api/v1/media/{id}/content", newPhoto).session(session))
            .andExpect(status().isOk());
    }

    @Test
    void navigationBoundsRespectTypesOwnershipAndFutureDates() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        mockMvc.perform(get(TIMELINE + "/bounds").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.firstDate").isEmpty())
            .andExpect(jsonPath("$.data.recentDate").isEmpty());
        for (String date : List.of("2023-12-31", "2024-02-29", "2999-01-01")) {
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(diaryJson(date, List.of())))
                .andExpect(status().isCreated());
        }
        mockMvc.perform(get(TIMELINE + "/bounds").session(owner))
            .andExpect(jsonPath("$.data.firstDate").value("2023-12-31"))
            .andExpect(jsonPath("$.data.lastDate").value("2999-01-01"))
            .andExpect(jsonPath("$.data.recentDate").value("2024-02-29"));
        mockMvc.perform(get(TIMELINE + "/bounds?types=study").session(owner))
            .andExpect(jsonPath("$.data.firstDate").isEmpty());
        mockMvc.perform(get(TIMELINE + "/bounds").session(other))
            .andExpect(jsonPath("$.data.firstDate").isEmpty());
        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2020"), fetchCsrfToken()).session(other)
            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"profile only\",\"summary\":null,\"coverMediaId\":null}"))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/bounds?types=study").session(other))
            .andExpect(jsonPath("$.data.firstDate").value("2020-01-01"))
            .andExpect(jsonPath("$.data.recentDate").isEmpty());
        mockMvc.perform(get(TIMELINE + "/bounds?types=unknown").session(owner)).andExpect(status().isBadRequest());
        mockMvc.perform(get(TIMELINE + "/bounds")).andExpect(status().isUnauthorized());
    }

    @Test
    void boundedTimelineIncludesOnlyOwnedProfilesWithinRange() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        for (int year : List.of(2020, 2024, 2028)) {
            mockMvc.perform(withCsrf(put("/api/v1/year-profiles/{year}", year), fetchCsrfToken())
                .session(owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"owned-year\",\"summary\":\"range-check\",\"coverMediaId\":null}"))
                .andExpect(status().isOk());
        }
        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2025"), fetchCsrfToken())
            .session(other).contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"other-year\",\"summary\":null,\"coverMediaId\":null}"))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/years?fromYear=2023&toYear=2026").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(1)))
            .andExpect(jsonPath("$.data[0].year").value(2024))
            .andExpect(jsonPath("$.data[0].hasRecords").value(false));
        mockMvc.perform(get(TIMELINE + "/years/2020").session(other))
            .andExpect(jsonPath("$.data.title").isEmpty());
        mockMvc.perform(get(TIMELINE + "/years?fromYear=2024").session(owner)).andExpect(status().isBadRequest());
        mockMvc.perform(get(TIMELINE + "/years?fromYear=1000&toYear=1200").session(owner)).andExpect(status().isBadRequest());
    }

    @Test
    void corridorPreviewsFollowBusinessDateFilterAndOwnership() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        long photo = uploadPng(session);
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken()).session(session)
            .contentType(MediaType.APPLICATION_JSON).content(diaryJson("2024-12-31", List.of(photo))))
            .andExpect(status().isCreated());
        var earlier = mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken()).session(session)
            .contentType(MediaType.APPLICATION_JSON).content(diaryJson("2024-02-29", List.of())))
            .andExpect(status().isCreated()).andReturn();
        String expectedId = com.jayway.jsonpath.JsonPath.read(earlier.getResponse().getContentAsString(), "$.data.id");
        mockMvc.perform(get(TIMELINE + "/years").session(session))
            .andExpect(jsonPath("$.data[0].preview.id").value(expectedId))
            .andExpect(jsonPath("$.data[0].preview.date").value("2024-02-29"));
        mockMvc.perform(get(TIMELINE + "/years/2024").session(session))
            .andExpect(jsonPath("$.data.months[0].preview").isEmpty())
            .andExpect(jsonPath("$.data.months[1].preview.id").value(expectedId))
            .andExpect(jsonPath("$.data.months[11].preview.coverMediaId").value(Long.toString(photo)));
        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(session))
            .andExpect(jsonPath("$.data[0].preview.id").value(expectedId));
        mockMvc.perform(get(TIMELINE + "/years/2024?types=study").session(session))
            .andExpect(jsonPath("$.data.months[1].preview").isEmpty());
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        mockMvc.perform(get(TIMELINE + "/years/2024").session(other))
            .andExpect(jsonPath("$.data.months[1].preview").isEmpty());
    }

    @Test
    void loginRotatesSessionIdAndInvalidatesCsrfToken() throws Exception {
        String username = randomUsername();
        String password = "test-long-password";
        var session = registerAndLogin(username, password);
        String prior = session.getId();
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), fetchCsrfToken()).session(session)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(java.util.Map.of("username", username, "password", password))))
            .andExpect(status().isOk()).andExpect(cookie().maxAge("XSRF-TOKEN", 0));
        assertNotEquals(prior, session.getId());
        mockMvc.perform(post("/api/v1/auth/logout").session(session))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(40302));
        mockMvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void rolledBackUploadDoesNotLeaveItsFileBehind() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        Path folder = Path.of(TEST_UPLOAD_DIR, Long.toString(currentUserId(session)));
        long mediaId = new TransactionTemplate(transactions).execute(status -> {
            try {
                long id = uploadPng(session);
                try (var files = Files.list(folder)) {
                    assertEquals(1, files.count());
                }
                status.setRollbackOnly();
                return id;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        try (var files = Files.list(folder)) {
            assertEquals(0, files.count());
        }
        mockMvc.perform(get("/api/v1/media/{id}", mediaId).session(session)).andExpect(status().isNotFound());
    }

    @Test
    void photoReferenceAndDeleteCannotBothSucceed() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        long photo = uploadPng(session);
        var csrf = fetchCsrfToken();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var attach = executor.submit(() -> {
                start.await();
                return mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf).session(session)
                    .contentType(MediaType.APPLICATION_JSON).content(diaryJson("2024-12-31", List.of(photo))))
                    .andReturn().getResponse().getStatus();
            });
            var remove = executor.submit(() -> {
                start.await();
                return mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", photo), csrf).session(session))
                    .andReturn().getResponse().getStatus();
            });
            start.countDown();
            int created = attach.get();
            int deleted = remove.get();
            assertTrue((created == 201 && deleted == 409) || (created == 404 && deleted == 200),
                "attach=" + created + ", delete=" + deleted);
        }
    }

    @Test
    void aggregationUsesBusinessDatesAndDoesNotCountMediaOrOtherUsers() throws Exception {
        var first = registerAndLogin(randomUsername(), "a-long-test-password");
        var second = registerAndLogin(randomUsername(), "another-test-password");
        var mediaA = uploadPng(first);
        var mediaB = uploadPng(first);
        long id = createDiary(first, "2024-12-31", List.of(mediaA, mediaB));
        createDiary(second, "2024-12-31", List.of());
        mockMvc.perform(withCsrf(post("/api/v1/study-records"), fetchCsrfToken()).session(first)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"content":"复盘","studyDate":"2024-12-31","noteId":null,"stageId":null}
                """)).andExpect(status().isCreated());
        mockMvc.perform(withCsrf(post("/api/v1/events"), fetchCsrfToken()).session(first)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"title":"新年","eventDate":"2025-01-01","description":"新的一页","mediaIds":[]}
                """)).andExpect(status().isCreated());
        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2023"), fetchCsrfToken()).session(first)
            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"封面年\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(get(TIMELINE + "/years").session(first))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(3)))
            .andExpect(jsonPath("$.data[0].year").value(2023))
            .andExpect(jsonPath("$.data[0].hasRecords").value(false))
            .andExpect(jsonPath("$.data[1].diaryCount").value(1))
            .andExpect(jsonPath("$.data[1].studyCount").value(1));
        mockMvc.perform(get(TIMELINE + "/months/2024/12").session(first).param("types", "diary"))
            .andExpect(jsonPath("$.data", hasSize(1)))
            .andExpect(jsonPath("$.data[0].diaryCount").value(1))
            .andExpect(jsonPath("$.data[0].studyCount").value(0));
        mockMvc.perform(get(TIMELINE + "/days/2024-12-31").session(first))
            .andExpect(jsonPath("$.data.diaries[0].id").value(Long.toString(id)))
            .andExpect(jsonPath("$.data.diaries[0].coverMediaId").value(Long.toString(mediaA)))
            .andExpect(jsonPath("$.data.diaries[0].content").doesNotExist());
        mockMvc.perform(withCsrf(put("/api/v1/diaries/{id}", id), fetchCsrfToken()).session(first)
            .contentType(MediaType.APPLICATION_JSON).content(diaryJson("2025-01-01", List.of(mediaA, mediaB))))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/days/2024-12-31").session(first))
            .andExpect(jsonPath("$.data.counts.diaryCount").value(0))
            .andExpect(jsonPath("$.data.counts.studyCount").value(1));
        mockMvc.perform(get(TIMELINE + "/days/2025-01-01").session(first))
            .andExpect(jsonPath("$.data.counts.diaryCount").value(1))
            .andExpect(jsonPath("$.data.counts.eventCount").value(1));
        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(first))
            .andExpect(jsonPath("$.data", hasSize(0)));
        mockMvc.perform(get(TIMELINE + "/days/2024-02-30").session(first)).andExpect(status().isBadRequest());
        mockMvc.perform(get(TIMELINE + "/years").session(first).param("types", "")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/diaries").session(first).param("from", "2025-01-01").param("to", "2024-01-01"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void paginationSeparatesCountsFromPageSize() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        long user = currentUserId(session);
        var arguments = java.util.stream.IntStream.rangeClosed(1, 21)
            .mapToObj(i -> new Object[]{user, "记录 " + i}).toList();
        jdbc.batchUpdate("""
            INSERT INTO diary(user_id,title,content,record_date,created_at,updated_at)
            VALUES(?,?,'摘要','2024-02-29','2024-02-29','2024-02-29')
            """, arguments);
        jdbc.batchUpdate("""
            INSERT INTO important_event(user_id,title,description,event_date,created_at,updated_at)
            VALUES(?,?,'摘要','2024-02-29','2024-02-29','2024-02-29')
            """, arguments);

        mockMvc.perform(get(TIMELINE + "/days/2024-02-29").session(session).param("diaryPage", "2"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.diaries", hasSize(1)))
            .andExpect(jsonPath("$.data.diaries[0].title").value("记录 21"))
            .andExpect(jsonPath("$.data.events", hasSize(20)))
            .andExpect(jsonPath("$.data.pagination.diary.total").value(21))
            .andExpect(jsonPath("$.data.pagination.diary.pages").value(2))
            .andExpect(jsonPath("$.data.pagination.event.page").value(1));
        mockMvc.perform(get(TIMELINE + "/years/2024").session(session).param("eventPage", "2"))
            .andExpect(jsonPath("$.data.months", hasSize(12)))
            .andExpect(jsonPath("$.data.months[1].eventCount").value(21))
            .andExpect(jsonPath("$.data.events", hasSize(1)))
            .andExpect(jsonPath("$.data.eventPagination.total").value(21));
        mockMvc.perform(get(TIMELINE + "/days/2024-02-29").session(session).param("diaryPage", "3"))
            .andExpect(jsonPath("$.data.diaries", hasSize(0)))
            .andExpect(jsonPath("$.data.counts.diaryCount").value(21));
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
            .content("{\"format\":\"json\",\"include\":[\"diaries\"],\"from\":\"2024-01-01\"}"))
            .andExpect(status().isBadRequest()).andExpect(header().doesNotExist("Content-Disposition"));
    }

    private long createDiary(MockHttpSession session, String date, List<Long> media) throws Exception {
        String response = mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken()).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(diaryJson(date, media)))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return idOf(response, "$.data.id");
    }

    private String diaryJson(String date, List<Long> media) throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of(
            "title", "日记标题", "content", "日记正文", "recordDate", date,
            "mediaIds", media.stream().map(String::valueOf).toList()));
    }
}
