package cn.mengw21.mylife.module.timeline;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 时间线导航、年/月/日查询及日汇总写入回归。 */
class TimelineFlowTest extends BaseIntegrationTest {

    private static final String TIMELINE = "/api/v1/timeline";

    @Test
    void pageIndexDeduplicatesDatesAndKeepsTheFullBookWhenFiltering() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        String index = TIMELINE + "/page-index";
        mockMvc.perform(get(index)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(index).session(owner).param("types", "note")).andExpect(status().isBadRequest());
        mockMvc.perform(get(index).session(owner).param("stageId", "0")).andExpect(status().isBadRequest());
        createDiary(owner, "2024-02-20", List.of());
        createDiary(owner, "2024-02-24", List.of());
        long id = createDiary(owner, "2024-02-22", List.of());
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(withCsrf(post("/api/v1/events"), fetchCsrfToken()).session(owner)
                    .contentType(MediaType.APPLICATION_JSON).content("""
                    {"title":"活动","eventDate":"2024-02-22"}
                    """)).andExpect(status().isCreated());
        }
        mockMvc.perform(get(index).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.dates", hasSize(3)))
            .andExpect(jsonPath("$.data.dates[1]").value("2024-02-22"))
            .andExpect(jsonPath("$.data.matchingDates").isEmpty());
        mockMvc.perform(get(index).session(other)).andExpect(jsonPath("$.data.dates", hasSize(0)));
        createDiary(owner, "2024-02-21", List.of());
        mockMvc.perform(withCsrf(delete("/api/v1/diaries/{id}", id), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        mockMvc.perform(get(index).session(owner).param("types", "diary"))
            .andExpect(jsonPath("$.data.dates", hasSize(4)))
            .andExpect(jsonPath("$.data.dates[2]").value("2024-02-22"))
            .andExpect(jsonPath("$.data.matchingDates", hasSize(3)))
            .andExpect(jsonPath("$.data.matchingDates[2]").value("2024-02-24"));
        mockMvc.perform(get(index).session(owner).param("types", "study"))
            .andExpect(jsonPath("$.data.matchingDates", hasSize(0)));
        mockMvc.perform(get("/api/v1/search").session(owner).param("q", "字".repeat(200)))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/search").session(owner).param("q", "字".repeat(201)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void dayPhotoMayDifferFromPreviewButNeverCrossesFilters() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        long mediaId = uploadPng(owner);
        createDiary(owner, "2024-02-29", List.of(mediaId));
        mockMvc.perform(withCsrf(post("/api/v1/events"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"title":"无图活动","eventDate":"2024-02-29"}
                """)).andExpect(status().isCreated());
        String month = TIMELINE + "/months/2024/2";
        for (String code : List.of("LIGHT_RAIN", "LIGHT_RAIN", "SUNNY")) {
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken()).session(owner)
                    .contentType(MediaType.APPLICATION_JSON).content("""
                    {"title":"天气","content":"窗外","recordDate":"2024-02-29","weatherCode":"%s"}
                    """.formatted(code))).andExpect(status().isCreated());
            if ("LIGHT_RAIN".equals(code)) {
                mockMvc.perform(get(month).session(owner))
                    .andExpect(jsonPath("$.data.days[0].weatherCode").value(code));
            }
        }
        mockMvc.perform(get(month).session(owner))
            .andExpect(jsonPath("$.data.days[0].preview.type").value("event"))
            .andExpect(jsonPath("$.data.days[0].preview.coverMediaId").isEmpty())
            .andExpect(jsonPath("$.data.days[0].coverMediaId").value(Long.toString(mediaId)))
            .andExpect(jsonPath("$.data.days[0].weatherCode").isEmpty())
            .andExpect(jsonPath("$.data.days[0].weatherCounts.LIGHT_RAIN").value(2))
            .andExpect(jsonPath("$.data.days[0].weatherCounts.SUNNY").value(1));
        mockMvc.perform(get(month).session(owner).param("types", "event"))
            .andExpect(jsonPath("$.data.days[0].coverMediaId").isEmpty())
            .andExpect(jsonPath("$.data.days[0].weatherCounts").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"diaries,recordDate", "events,eventDate", "study-records,studyDate"})
    void recordWritesRejectDatesOutsideTheTimeline(String endpoint, String dateField) throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var fields = new java.util.HashMap<String, String>();
        fields.put("title", "日期边界");
        fields.put(dateField, "0999-12-31");
        if (!endpoint.equals("events")) {
            fields.put("content", "早于年鉴可见范围");
        }
        mockMvc.perform(withCsrf(post("/api/v1/" + endpoint), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(fields)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40001))
            .andExpect(jsonPath("$.message").value("请求体格式错误"));
    }

    @Test
    void monthlyReviewPreservesExistingFieldsForLegacyEditsAndProtectsItsCover() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        long photoId = uploadPng(owner);
        String profileUrl = "/api/v1/month-profiles/2026/6";
        String content = objectMapper.writeValueAsString(java.util.Map.of(
            "title", "毕业的月份", "summary", "六月留下的文字", "coverMediaId", Long.toString(photoId)
        ));

        mockMvc.perform(withCsrf(put(profileUrl), fetchCsrfToken()).session(other)
                .contentType(MediaType.APPLICATION_JSON).content(content))
            .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(put(profileUrl), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(content))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.coverMediaId").value(Long.toString(photoId)));
        mockMvc.perform(withCsrf(put(profileUrl), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(content))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40908));
        mockMvc.perform(withCsrf(put(profileUrl), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"title":null,"expectedVersion":1}
                    """))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.summary").value("六月留下的文字"))
            .andExpect(jsonPath("$.data.coverMediaId").value(Long.toString(photoId)));
        mockMvc.perform(get(profileUrl).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.summary").value("六月留下的文字"));
        mockMvc.perform(get(profileUrl).session(other))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.summary").isEmpty())
            .andExpect(jsonPath("$.data.coverMediaId").isEmpty());
        mockMvc.perform(get(TIMELINE + "/years/2026").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.months[5].hasSummary").value(true))
            .andExpect(jsonPath("$.data.months[5].coverMediaId").value(Long.toString(photoId)))
            .andExpect(jsonPath("$.data.months[5].hasRecords").value(false));
        mockMvc.perform(get(TIMELINE + "/bounds").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.firstDate").value("2026-06-01"));
        mockMvc.perform(get(TIMELINE + "/years").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(1)))
            .andExpect(jsonPath("$.data[0].year").value(2026))
            .andExpect(jsonPath("$.data[0].hasRecords").value(false));
        mockMvc.perform(get(TIMELINE + "/years").session(other))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));
        mockMvc.perform(get(TIMELINE + "/years").session(owner).param("fromYear", "2025").param("toYear", "2025"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", photoId), fetchCsrfToken()).session(owner))
            .andExpect(status().isConflict());
        mockMvc.perform(withCsrf(put(profileUrl), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"title":null,"summary":null,"coverMediaId":null,"expectedVersion":2}
                    """))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.coverMediaId").isEmpty());
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", photoId), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/bounds").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.firstDate").isEmpty());
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactions;

    @Test
    void savesStandaloneMonthTitleAndLimitsItToTheOwner() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2024/13"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"无效月份\"}"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2024/2"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"开学前整理笔记\"}"))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/bounds").session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.firstDate").value("2024-02-01"))
            .andExpect(jsonPath("$.data.firstRecordDate").isEmpty())
            .andExpect(jsonPath("$.data.lastRecordDate").isEmpty())
            .andExpect(jsonPath("$.data.recentDate").isEmpty());
        mockMvc.perform(get(TIMELINE + "/years/2024").session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.months[1].title").value("开学前整理笔记"))
            .andExpect(jsonPath("$.data.months[1].hasRecords").value(false));
        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(other))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").isEmpty());
        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2024/2"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"   \",\"expectedVersion\":1}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").isEmpty());
        mockMvc.perform(get(TIMELINE + "/bounds").session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.firstDate").isEmpty());
    }

    @Test
    void stageAndDateFiltersAgreeAcrossTimelineAndSearch() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        var stageResult = mockMvc.perform(withCsrf(post("/api/v1/life-stages"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"大学","startDate":"2024-01-01"}
                    """))
            .andExpect(status().isCreated()).andReturn();
        long stage = idOf(stageResult.getResponse().getContentAsString(), "$.data.id");
        String stageId = Long.toString(stage);
        var diaryResult = mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"筛选目标","content":"正文","recordDate":"2024-02-29","stageId":"%s"}
                    """.formatted(stageId)))
            .andExpect(status().isCreated()).andReturn();
        String diaryId = Long.toString(idOf(diaryResult.getResponse().getContentAsString(), "$.data.id"));
        createDiary(owner, "2024-02-29", List.of());
        createDiary(owner, "2023-01-01", List.of());
        mockMvc.perform(get(TIMELINE + "/page-index").param("stageId", stageId).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.dates", hasSize(2)))
            .andExpect(jsonPath("$.data.matchingDates", hasSize(1)))
            .andExpect(jsonPath("$.data.matchingDates[0]").value("2024-02-29"));
        mockMvc.perform(get(TIMELINE + "/bounds").param("stageId", stageId).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.firstDate").value("2024-02-29"));
        mockMvc.perform(get(TIMELINE + "/years").param("stageId", stageId).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(1)))
            .andExpect(jsonPath("$.data[0].diaryCount").value(1))
            .andExpect(jsonPath("$.data[0].preview.id").value(diaryId));
        mockMvc.perform(get(TIMELINE + "/years/2024").param("stageId", stageId).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.months[1].diaryCount").value(1));
        mockMvc.perform(get(TIMELINE + "/months/2024/2").param("stageId", stageId).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.days[0].preview.id").value(diaryId));
        mockMvc.perform(get(TIMELINE + "/days/2024-02-29").param("stageId", stageId).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.counts.diaryCount").value(1))
            .andExpect(jsonPath("$.data.diaries[0].id").value(diaryId));
        mockMvc.perform(get("/api/v1/search").param("q", "筛选").param("stageId", stageId)
                .param("from", "2024-02-29").param("to", "2024-02-29").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].id").value(diaryId));
        mockMvc.perform(get("/api/v1/search").param("q", "").param("stageId", stageId)
                .param("to", "2024-02-28").session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/v1/search").param("q", "").param("stageId", stageId).session(other))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/v1/search").param("q", "").param("from", "2025-01-01")
                .param("to", "2024-01-01").session(owner))
            .andExpect(status().isBadRequest());
    }

    @Test
    void crossYearEditMovesSearchAndTimelineAndRollsBackFailedPhotoReplacement() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        long originalPhoto = uploadPng(session);
        long newPhoto = uploadPng(session);
        long id = createDiary(session, "2024-12-31", List.of(originalPhoto));
        String update = withDiaryVersion(diaryJson("2025-01-01", List.of(newPhoto)), 0);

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
            .andExpect(jsonPath("$.data.days[0].preview.id").value(expectedId));
        mockMvc.perform(get(TIMELINE + "/years/2024?types=study").session(session))
            .andExpect(jsonPath("$.data.months[1].preview").isEmpty());
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        mockMvc.perform(get(TIMELINE + "/years/2024").session(other))
            .andExpect(jsonPath("$.data.months[1].preview").isEmpty());
    }

    @Test
    void monthDetailKeepsRequestedPeriodAndSparseScopedDays() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        createDiary(owner, "2024-02-29", List.of());
        createDiary(owner, "2024-02-01", List.of());
        createDiary(owner, "2024-03-01", List.of());
        createDiary(other, "2024-02-15", List.of());

        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.year").value(2024))
            .andExpect(jsonPath("$.data.month").value(2))
            .andExpect(jsonPath("$.data.days", hasSize(2)))
            .andExpect(jsonPath("$.data.days[0].date").value("2024-02-01"))
            .andExpect(jsonPath("$.data.days[1].date").value("2024-02-29"));
        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(owner).param("types", "study"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.year").value(2024))
            .andExpect(jsonPath("$.data.month").value(2))
            .andExpect(jsonPath("$.data.days", hasSize(0)));
        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(other))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.days", hasSize(1)))
            .andExpect(jsonPath("$.data.days[0].date").value("2024-02-15"));
        mockMvc.perform(get(TIMELINE + "/months/2023/2").session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.year").value(2023))
            .andExpect(jsonPath("$.data.month").value(2))
            .andExpect(jsonPath("$.data.days", hasSize(0)));
        mockMvc.perform(get(TIMELINE + "/months/2024/13").session(owner))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(owner).param("types", ""))
            .andExpect(status().isBadRequest());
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
            .andExpect(jsonPath("$.data.days", hasSize(1)))
            .andExpect(jsonPath("$.data.days[0].diaryCount").value(1))
            .andExpect(jsonPath("$.data.days[0].studyCount").value(0));
        mockMvc.perform(get(TIMELINE + "/days/2024-12-31").session(first))
            .andExpect(jsonPath("$.data.diaries[0].id").value(Long.toString(id)))
            .andExpect(jsonPath("$.data.diaries[0].coverMediaId").value(Long.toString(mediaA)))
            .andExpect(jsonPath("$.data.diaries[0].content").doesNotExist());
        mockMvc.perform(withCsrf(put("/api/v1/diaries/{id}", id), fetchCsrfToken()).session(first)
            .contentType(MediaType.APPLICATION_JSON).content(withDiaryVersion(diaryJson("2025-01-01", List.of(mediaA, mediaB)), 0)))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/days/2024-12-31").session(first))
            .andExpect(jsonPath("$.data.counts.diaryCount").value(0))
            .andExpect(jsonPath("$.data.counts.studyCount").value(1));
        mockMvc.perform(get(TIMELINE + "/days/2025-01-01").session(first))
            .andExpect(jsonPath("$.data.counts.diaryCount").value(1))
            .andExpect(jsonPath("$.data.counts.eventCount").value(1));
        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(first))
            .andExpect(jsonPath("$.data.days", hasSize(0)));
        mockMvc.perform(get(TIMELINE + "/days/2024-02-30").session(first)).andExpect(status().isBadRequest());
        mockMvc.perform(get(TIMELINE + "/years").session(first).param("types", "")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/diaries").session(first).param("from", "2025-01-01").param("to", "2024-01-01"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void paginationSeparatesCountsFromPageSize() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        var csrf = fetchCsrfToken();
        for (int i = 1; i <= 21; i++) {
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf).session(session)
                    .contentType(MediaType.APPLICATION_JSON).content("""
                        {"title":"记录 %d","content":"摘要","recordDate":"2024-02-29"}
                        """.formatted(i)))
                .andExpect(status().isCreated());
            mockMvc.perform(withCsrf(post("/api/v1/events"), csrf).session(session)
                    .contentType(MediaType.APPLICATION_JSON).content("""
                        {"title":"事件 %d","description":"摘要","eventDate":"2024-02-29"}
                        """.formatted(i)))
                .andExpect(status().isCreated());
        }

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
    void concurrentWritesKeepBothRecordsAndDeletingPreviewSelectsTheNextEntry() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> {
                start.await();
                return createDiary(session, "2024-02-29", List.of());
            });
            var second = executor.submit(() -> {
                start.await();
                return createDiary(session, "2024-02-29", List.of());
            });
            start.countDown();
            long firstId = first.get(15, TimeUnit.SECONDS);
            long secondId = second.get(15, TimeUnit.SECONDS);
            var month = get(TIMELINE + "/months/2024/2").session(session);
            String response = mockMvc.perform(month)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days[0].diaryCount").value(2))
                .andReturn().getResponse().getContentAsString();
            long previewId = idOf(response, "$.data.days[0].preview.id");
            long remainingId = previewId == firstId ? secondId : firstId;
            var csrf = fetchCsrfToken();
            mockMvc.perform(withCsrf(delete("/api/v1/diaries/{id}", previewId), csrf).session(session))
                .andExpect(status().isOk());
            mockMvc.perform(month)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days[0].diaryCount").value(1))
                .andExpect(jsonPath("$.data.days[0].preview.id").value(Long.toString(remainingId)));
        }
    }

    @Test
    void rollingBackAfterDiaryCreationAlsoRemovesItsSummary() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        long userId = currentUserId(session);
        String countSummaries = "SELECT COUNT(*) FROM timeline_daily_summary WHERE user_id = ?";
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            assertDoesNotThrow(() -> createDiary(session, "2024-02-29", List.of()));
            assertEquals(1L, jdbc.queryForObject(countSummaries, Long.class, userId));
            status.setRollbackOnly();
        });
        assertEquals(0L, jdbc.queryForObject(countSummaries, Long.class, userId));
        mockMvc.perform(get(TIMELINE + "/months/2024/2").session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.days", hasSize(0)));
    }

    @ParameterizedTest
    @CsvSource({"study-records, content, studyDate, studyCount", "events, description, eventDate, eventCount"})
    void movingAndDeletingRecordsUpdatesTheSummary(String resource, String bodyField, String dateField,
                                                   String countField) throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        var csrf = fetchCsrfToken();
        String endpoint = "/api/v1/" + resource;
        String payload = """
            {"expectedVersion":0,"title":"跨月记录","%s":"正文","%s":"2025-09-30"}
            """.formatted(bodyField, dateField);
        String response = mockMvc.perform(withCsrf(post(endpoint), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = idOf(response, "$.data.id");

        mockMvc.perform(withCsrf(put(endpoint + "/{id}", id), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(payload.replace("2025-09-30", "2025-10-01")))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/months/2025/9").session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.days", hasSize(0)));
        mockMvc.perform(get(TIMELINE + "/months/2025/10").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.days[0]." + countField).value(1))
            .andExpect(jsonPath("$.data.days[0].preview.id").value(Long.toString(id)));

        mockMvc.perform(withCsrf(delete(endpoint + "/{id}", id), csrf).session(session))
            .andExpect(status().isOk());
        mockMvc.perform(get(TIMELINE + "/months/2025/10").session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.days", hasSize(0)));
    }
}
