package cn.mengw21.mylife.module.trial.seed;

import cn.mengw21.mylife.module.trial.illustration.CollegeLifeIllustrations;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
    "mylife.trial.enabled=true",
    "mylife.trial.college-life-seed-enabled=true"
})
class CollegeLifeTemplateSeedTest extends BaseIntegrationTest {

    @Autowired
    private CollegeLifeTemplateSeed seed;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private CollegeLifeIllustrations illustrations;

    @Test
    void assignsSeasonalWeatherOnlyToMissingTemplateDiaries() {
        runSeed();
        long templateId = templateUserId();
        assertEquals(0, jdbc.queryForObject("""
            SELECT COUNT(*) FROM diary
            WHERE user_id = ? AND (
                weather_code IS NULL
                OR (weather_code IN ('HEAVY_SNOW', 'LIGHT_SNOW') AND MONTH(record_date) BETWEEN 3 AND 11)
            )
            """, Integer.class, templateId));
        assertTrue(jdbc.queryForObject("""
            SELECT COUNT(DISTINCT weather_code) FROM diary WHERE user_id = ?
            """, Integer.class, templateId) >= 8);
        jdbc.update("""
            UPDATE diary SET weather_code = 'RAINBOW'
            WHERE user_id = ? AND record_date = '2022-09-04'
            """, templateId);
        jdbc.update("""
            INSERT INTO diary (user_id, title, content, record_date, created_at, updated_at)
            VALUES (?, '同一天', '测试天气补齐', '2022-09-04', NOW(3), NOW(3))
            """, templateId);
        runSeed();
        assertEquals(2, jdbc.queryForObject("""
            SELECT COUNT(*) FROM diary
            WHERE user_id = ? AND record_date = '2022-09-04' AND weather_code = 'RAINBOW'
            """, Integer.class, templateId));
    }

    @Test
    void backfillsTheTemplateAlbumAndServesTheSameImageFromBothRoutes() throws Exception {
        runSeed();
        long templateId = templateUserId();
        long originalId = findTemplateMediaId(templateId, "2022-09-04");
        jdbc.update("""
            DELETE FROM media_file
            WHERE user_id = ? AND template_illustration_date = '2022-09-08'
            """, templateId);
        runSeed();

        int imageCount = illustrations.catalog().illustrations().size();
        assertEquals(imageCount, jdbc.queryForObject("""
            SELECT COUNT(*) FROM media_file
            WHERE user_id = ? AND template_illustration_date IS NOT NULL AND storage_key IS NULL
            """, Integer.class, templateId));
        assertEquals(originalId, findTemplateMediaId(templateId, "2022-09-04"));

        MockHttpSession guest = enterCollegeLife();
        long privateId = uploadPng(guest);
        mockMvc.perform(get("/api/v1/media").param("pageSize", "1").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(imageCount + 1))
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(privateId)))
            .andExpect(jsonPath("$.data.records[0].templatePhoto").value(false));
        mockMvc.perform(get("/api/v1/media").param("pageSize", "1").param("page", "2").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.records[0].templatePhoto").value(true));

        mockMvc.perform(get("/api/v1/media").param("ownedOnly", "true").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(privateId)));

        mockMvc.perform(get("/api/v1/yearbook/photos/{id}/entries", originalId).session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].date").value("2022-09-04"));
        mockMvc.perform(get("/api/v1/search").param("q", "").param("types", "diary")
                .param("from", "2022-09-04").param("to", "2022-09-04").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.records[0].illustrationId").value("2022-09-04"));
        byte[] albumImage = mockMvc.perform(get("/api/v1/media/{id}/content", originalId).session(guest))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/webp"))
            .andReturn().getResponse().getContentAsByteArray();
        byte[] diaryImage = mockMvc.perform(get("/api/v1/trial/illustrations/2022-09-04").session(guest))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        assertTrue(albumImage.length > 0);
        assertArrayEquals(diaryImage, albumImage);
        var thumbnail = mockMvc.perform(get("/api/v1/media/{id}/thumbnail", originalId).session(guest))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertTrue(thumbnail.length > 0 && thumbnail.length < albumImage.length);
    }

    @Test
    void editsAndHidesTemplatePhotosOnlyForTheCurrentTrial() throws Exception {
        runSeed();
        long templateId = templateUserId();
        long photoId = findTemplateMediaId(templateId, "2022-09-04");
        String originalDescription = jdbc.queryForObject(
            "SELECT description FROM media_file WHERE id = ?", String.class, photoId);
        MockHttpSession first = enterCollegeLife();
        MockHttpSession second = enterCollegeLife();

        updatePhotoDescription(first, photoId, "  体验者自己的说明  ")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(Long.toString(photoId)))
            .andExpect(jsonPath("$.data.description").value("体验者自己的说明"));
        mockMvc.perform(get("/api/v1/media/{id}", photoId).session(second))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").value(originalDescription));
        updatePhotoDescription(first, photoId, "")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").doesNotExist());
        mockMvc.perform(get("/api/v1/media/{id}", photoId).session(first))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").doesNotExist());

        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", photoId), fetchCsrfToken()).session(first))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/media").session(first))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(illustrations.catalog().illustrations().size() - 1));
        mockMvc.perform(get("/api/v1/media/{id}/content", photoId).session(first))
            .andExpect(status().isNotFound());
        updatePhotoDescription(first, photoId, "再编辑")
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/trial/illustrations/2022-09-04").session(first))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/media/{id}/content", photoId).session(second))
            .andExpect(status().isOk());

        long firstId = currentUserId(first);
        mockMvc.perform(withCsrf(post("/api/v1/auth/logout"), fetchCsrfToken()).session(first))
            .andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject(
            "SELECT COUNT(*) FROM trial_media_override WHERE trial_user_id = ?", Integer.class, firstId));
        mockMvc.perform(get("/api/v1/media/{id}", photoId).session(enterCollegeLife()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").value(originalDescription));
    }

    @Test
    void rejectsCrossAccountPhotosAndKeepsNormalDescriptionUpdatesWorking() throws Exception {
        runSeed();
        long templateId = templateUserId();
        long templatePhoto = findTemplateMediaId(templateId, "2022-09-04");
        jdbc.update("""
            INSERT INTO media_file (user_id, storage_key, original_name, mime_type, size_bytes, sha256, created_at)
            VALUES (?, 'album-test/private.png', 'private.png', 'image/png', 1, REPEAT('0', 64), UTC_TIMESTAMP(3))
            """, templateId);
        long privateTemplatePhoto = jdbc.queryForObject(
            "SELECT id FROM media_file WHERE storage_key = 'album-test/private.png'", Long.class);

        MockHttpSession guest = enterCollegeLife();
        MockHttpSession ordinary = registerAndLogin(randomUsername(), "pass12345");
        long ordinaryPhoto = uploadPng(ordinary);
        mockMvc.perform(get("/api/v1/media/{id}/content", privateTemplatePhoto).session(guest))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/media/{id}", ordinaryPhoto).session(guest))
            .andExpect(status().isNotFound());
        updatePhotoDescription(ordinary, templatePhoto, "越权")
            .andExpect(status().isNotFound());
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", templatePhoto), fetchCsrfToken()).session(ordinary))
            .andExpect(status().isNotFound());
        updatePhotoDescription(ordinary, ordinaryPhoto, "字".repeat(501))
            .andExpect(status().isBadRequest());
        updatePhotoDescription(ordinary, ordinaryPhoto, "新描述")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.templatePhoto").value(false));
        mockMvc.perform(get("/api/v1/media/{id}", ordinaryPhoto).session(ordinary))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").value("新描述"));
    }

    @Test
    void installsAllThreeRecordTypesAndKeepsThemAfterRunningAgain() throws Exception {
        long ordinaryId = currentUserId(registerAndLogin(randomUsername(), "pass12345"));

        runSeed();
        long installedId = templateUserId();
        assertNotEquals(ordinaryId, installedId);
        runSeed();
        assertEquals(installedId, templateUserId());
        assertTemplateRecordCounts(installedId);

        mockMvc.perform(get("/api/v1/trial/templates"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(true))
            .andExpect(jsonPath("$.data.templates[0].key").value("college-life"))
            .andExpect(jsonPath("$.data.templates[0].name").value("一名普通计算机专业学生的大学四年"));

        MockHttpSession guest = enterCollegeLife();

        mockMvc.perform(get("/api/v1/timeline/bounds").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.firstDate").value("2022-09-04"))
            .andExpect(jsonPath("$.data.lastDate").value("2026-06-24"));
        mockMvc.perform(get("/api/v1/timeline/years").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(5))
            .andExpect(jsonPath("$.data[0].title").value("离家后的第一个学期"))
            .andExpect(jsonPath("$.data[1].title").value("和同学做第一个系统"))
            .andExpect(jsonPath("$.data[2].title").value("课程之外的小账本"))
            .andExpect(jsonPath("$.data[3].title").value("暑期实习与第一次秋招"))
            .andExpect(jsonPath("$.data[4].title").value("毕业与第一份工作"))
            .andExpect(jsonPath("$.data[4].preview.title").value("春季返校"));
        mockMvc.perform(get("/api/v1/timeline/years/2026").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("毕业与第一份工作"))
            .andExpect(jsonPath("$.data.summary").isNotEmpty())
            .andExpect(jsonPath("$.data.coverMediaId").doesNotExist());
        mockMvc.perform(get("/api/v1/timeline/days/2022-09-04").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.events[0].title").value("报到"))
            .andExpect(jsonPath("$.data.diaries.length()").value(1));
        mockMvc.perform(get("/api/v1/timeline/days/2024-02-29").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.diaries[0].title").value("课表上多出来一天"));
        long studyId = jdbc.queryForObject(
            "SELECT id FROM study_record WHERE user_id = ? AND study_date = '2022-09-26'",
            Long.class,
            installedId
        );
        mockMvc.perform(get("/api/v1/study-records/{id}", studyId).session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("装好 C 语言上机环境"))
            .andExpect(jsonPath("$.data.understanding").isNotEmpty())
            .andExpect(jsonPath("$.data.questions").isNotEmpty());
        mockMvc.perform(get("/api/v1/timeline/days/2026-01-11").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.studyRecords[0].title").value("让代码助手起草第一版"));
        mockMvc.perform(get("/api/v1/timeline/days/2026-06-24").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.diaries[0].title").value("校门外还有一段路"));
    }

    @Test
    void backfillsMissingYearProfilesAndRespectsPersonalTimelineTitles() throws Exception {
        runSeed();
        long userId = templateUserId();
        jdbc.update("DELETE FROM year_profile WHERE user_id = ? AND year = 2026", userId);
        jdbc.update("UPDATE year_profile SET title = ? WHERE user_id = ? AND year = 2025", "本地年度标题", userId);
        Long finalDiaryId = jdbc.queryForObject(
            "SELECT id FROM diary WHERE user_id = ? AND record_date = '2026-06-24'",
            Long.class,
            userId
        );
        MockHttpSession guest = enterCollegeLife();

        runSeed();

        assertEquals(userId, templateUserId());
        assertEquals(finalDiaryId, jdbc.queryForObject(
            "SELECT id FROM diary WHERE user_id = ? AND record_date = '2026-06-24'",
            Long.class,
            userId
        ));
        assertTemplateRecordCounts(userId);
        mockMvc.perform(get("/api/v1/timeline/years/2025").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("本地年度标题"));
        mockMvc.perform(get("/api/v1/timeline/years/2026").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("毕业与第一份工作"));
        mockMvc.perform(get("/api/v1/year-profiles").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(withCsrf(put("/api/v1/year-profiles/2026"), fetchCsrfToken()).session(guest)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"这次体验的标题\"}"))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/timeline/years/2026").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("这次体验的标题"));
        mockMvc.perform(get("/api/v1/timeline/years/2026").session(enterCollegeLife()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("毕业与第一份工作"));
    }

    @Test
    void backfillsMonthTitlesAndKeepsGuestChangesPrivate() throws Exception {
        runSeed();
        long templateId = templateUserId();
        jdbc.update("DELETE FROM month_profile WHERE user_id = ? AND year = 2023 AND month = 6", templateId);
        jdbc.update("UPDATE month_profile SET title = ? WHERE user_id = ? AND year = 2023 AND month = 7",
            "模板已有标题", templateId);
        runSeed();

        var first = enterCollegeLife();
        mockMvc.perform(get("/api/v1/timeline/years/2023").param("types", "event").session(first))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.months[5].title").value("四级考过一回，大一也收了尾"))
            .andExpect(jsonPath("$.data.months[5].hasSummary").value(true))
            .andExpect(jsonPath("$.data.months[6].title").value("模板已有标题"));

        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2023/6"), fetchCsrfToken()).session(first)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"  体验月度标题  \"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("体验月度标题"));
        mockMvc.perform(get("/api/v1/timeline/months/2023/6").session(first))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("体验月度标题"));

        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2023/6"), fetchCsrfToken()).session(first)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":null,\"expectedVersion\":1}"))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/timeline/years/2023").session(first))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.months[5].title").isEmpty())
            .andExpect(jsonPath("$.data.months[5].preview.illustrationId").value("2023-06-08"));
        mockMvc.perform(get("/api/v1/timeline/months/2023/6").session(enterCollegeLife()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("四级考过一回，大一也收了尾"));
        mockMvc.perform(get("/api/v1/month-profiles/2023/6").session(enterCollegeLife()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.summary").value(containsString("树和图的错题")));
    }

    @Test
    void displaysCoversForAllRecordedMonthsAndUsesTheSameIllustrationInTheDiary() throws Exception {
        runSeed();
        MockHttpSession guest = enterCollegeLife();
        mockMvc.perform(get("/api/v1/timeline/years").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].illustrationId").value("2022-10-22"))
            .andExpect(jsonPath("$.data[1].illustrationId").value("2023-06-08"))
            .andExpect(jsonPath("$.data[2].illustrationId").value("2024-03-20"))
            .andExpect(jsonPath("$.data[3].illustrationId").value("2025-10-23"))
            .andExpect(jsonPath("$.data[4].illustrationId").value("2026-06-10"));

        int illustratedMonths = 0;
        for (int year = 2022; year <= 2026; year++) {
            var response = mockMvc.perform(get("/api/v1/timeline/years/{year}", year).session(guest))
                .andExpect(status().isOk()).andReturn().getResponse();
            var months = objectMapper.readTree(response.getContentAsByteArray()).path("data").path("months");
            for (var month : months) {
                if (!month.path("hasRecords").asBoolean()) {
                    assertTrue(month.path("preview").isNull());
                    assertTrue(month.path("title").isNull());
                    assertFalse(month.path("hasSummary").asBoolean());
                    continue;
                }
                assertTrue(month.path("title").isTextual() && !month.path("title").asText().isBlank());
                assertTrue(month.path("hasSummary").asBoolean());
                var preview = month.path("preview");
                LocalDate date = LocalDate.parse(preview.path("illustrationId").asText());
                assertEquals(year, date.getYear());
                assertEquals(month.path("month").asInt(), date.getMonthValue());
                assertEquals(date.toString(), preview.path("date").asText());
                assertEquals("diary", preview.path("type").asText());
                illustratedMonths++;
            }
        }
        assertEquals(46, illustratedMonths);

        var month = mockMvc.perform(get("/api/v1/timeline/months/2022/9").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.days[0].preview.illustrationId").value("2022-09-04"))
            .andReturn().getResponse();
        String diaryId = objectMapper.readTree(month.getContentAsByteArray()).path("data").path("days")
            .get(0).path("preview").path("id").asText();
        mockMvc.perform(get("/api/v1/diaries/{id}", diaryId).session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.illustrationId").value("2022-09-04"))
            .andExpect(jsonPath("$.data.mediaIds.length()").value(0));
        mockMvc.perform(get("/api/v1/timeline/years/2022").param("types", "event").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.months[8].preview.type").value("event"))
            .andExpect(jsonPath("$.data.months[8].preview.illustrationId").doesNotExist());

        String illustrationPath = "/api/v1/trial/illustrations/2022-09-04";
        var image = mockMvc.perform(get(illustrationPath).session(guest))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/webp"))
            .andReturn().getResponse().getContentAsByteArray();
        assertEquals("WEBP", new String(image, 8, 4, StandardCharsets.US_ASCII));
        var small = mockMvc.perform(get(illustrationPath).param("size", "small").session(guest))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        assertTrue(small.length > 0 && small.length < image.length);
        mockMvc.perform(get(illustrationPath)).andExpect(status().isUnauthorized());
        var regular = registerAndLogin(randomUsername(), "pass12345");
        mockMvc.perform(get(illustrationPath).session(regular)).andExpect(status().isNotFound());
        mockMvc.perform(get(illustrationPath).param("size", "small").session(regular))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/timeline/years/2022").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.months[8].preview.illustrationId").value("2022-09-07"));
        var septemberCover = mockMvc.perform(get("/api/v1/timeline/days/2022-09-07").session(guest))
            .andExpect(status().isOk())
            .andReturn().getResponse();
        String septemberDiaryId = objectMapper.readTree(septemberCover.getContentAsByteArray())
            .path("data").path("diaries").get(0).path("id").asText();
        mockMvc.perform(withCsrf(delete("/api/v1/diaries/{id}", septemberDiaryId), fetchCsrfToken()).session(guest))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/timeline/years/2022").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.illustrationId").value("2022-10-22"))
            .andExpect(jsonPath("$.data.months[8].preview.illustrationId").value("2022-09-04"));

        var annualCover = mockMvc.perform(get("/api/v1/timeline/days/2022-10-22").session(guest))
            .andExpect(status().isOk())
            .andReturn().getResponse();
        String annualDiaryId = objectMapper.readTree(annualCover.getContentAsByteArray())
            .path("data").path("diaries").get(0).path("id").asText();
        mockMvc.perform(withCsrf(delete("/api/v1/diaries/{id}", annualDiaryId), fetchCsrfToken()).session(guest))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/timeline/years/2022").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.illustrationId").doesNotExist());
    }

    @Test
    void diaryIllustrationFollowsOnlyTheGuestsCopyUntilExplicitlyRemoved() throws Exception {
        runSeed();
        MockHttpSession guest = enterCollegeLife();
        MockHttpSession other = enterCollegeLife();
        Long id = jdbc.queryForObject("""
            SELECT id FROM diary WHERE user_id = ? AND record_date = '2026-06-24'
            """, Long.class, templateUserId());
        String path = "/api/v1/diaries/" + id;
        var detail = mockMvc.perform(get(path).session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.illustrationId").value("2026-06-24"))
            .andReturn().getResponse();
        long version = objectMapper.readTree(detail.getContentAsByteArray()).path("data").path("version").asLong();
        var edit = objectMapper.createObjectNode()
            .put("title", "我的新标题")
            .put("content", "回头再看。")
            .put("recordDate", "2021-06-01")
            .put("expectedVersion", version);
        mockMvc.perform(withCsrf(put(path), fetchCsrfToken()).session(guest)
                .contentType(MediaType.APPLICATION_JSON).content(edit.toString()))
            .andExpect(status().isOk());
        mockMvc.perform(get(path).session(guest))
            .andExpect(jsonPath("$.data.illustrationId").value("2026-06-24"))
            .andExpect(jsonPath("$.data.mediaIds.length()").value(0));
        mockMvc.perform(get("/api/v1/timeline/days/2021-06-01").session(guest))
            .andExpect(jsonPath("$.data.diaries[0].illustrationId").value("2026-06-24"));
        long photo = findTemplateMediaId(templateUserId(), "2026-06-24");
        String links = "/api/v1/yearbook/photos/{id}/entries";
        mockMvc.perform(get(links, photo).session(guest))
            .andExpect(jsonPath("$.data[0].date").value("2021-06-01"))
            .andExpect(jsonPath("$.data[0].id").value(id.toString()));
        mockMvc.perform(get("/api/v1/timeline/records").param("q", "我的新标题").session(guest))
            .andExpect(jsonPath("$.data.records[0].illustrationId").value("2026-06-24"));
        edit.put("expectedVersion", version + 1).put("removeIllustration", true);
        mockMvc.perform(withCsrf(put(path), fetchCsrfToken()).session(guest)
                .contentType(MediaType.APPLICATION_JSON).content(edit.toString()))
            .andExpect(status().isOk());
        mockMvc.perform(get(path).session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.illustrationId").doesNotExist());
        mockMvc.perform(get(links, photo).session(guest))
            .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get(links, photo).session(other))
            .andExpect(jsonPath("$.data[0].date").value("2026-06-24"));
        mockMvc.perform(get(path).session(other))
            .andExpect(jsonPath("$.data.illustrationId").value("2026-06-24"))
            .andExpect(jsonPath("$.data.title").value("校门外还有一段路"));
        mockMvc.perform(get("/api/v1/search").session(guest)
                .param("q", "校门外还有一段路").param("types", "media")
                .param("from", "2026-06-24").param("to", "2026-06-24"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void concurrentInitializationKeepsOnlyOneCompleteTemplate() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> runSeedWhenReady(ready, start));
            var second = executor.submit(() -> runSeedWhenReady(ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            first.get(35, TimeUnit.SECONDS);
            second.get(35, TimeUnit.SECONDS);
        }

        assertTemplateRecordCounts(templateUserId());
    }

    private MockHttpSession enterCollegeLife() throws Exception {
        var result = mockMvc.perform(withCsrf(post("/api/v1/trial/session"), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"templateKey\":\"college-life\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.trial").value(true))
            .andReturn();
        MockHttpSession guest = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(guest);
        return guest;
    }

    private void runSeedWhenReady(CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            assertTrue(start.await(5, TimeUnit.SECONDS));
            runSeed();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private void runSeed() {
        // 基类先清空测试库，重新调用真实启动入口进行验证。
        seed.run(new DefaultApplicationArguments());
    }

    private long templateUserId() {
        return jdbc.queryForObject("SELECT id FROM t_user WHERE trial_template_key = 'college-life'", Long.class);
    }

    private long findTemplateMediaId(long userId, String date) {
        return jdbc.queryForObject("""
            SELECT id FROM media_file WHERE user_id = ? AND template_illustration_date = ?
            """, Long.class, userId, date);
    }

    private ResultActions updatePhotoDescription(MockHttpSession session, long mediaId, String description) throws Exception {
        return mockMvc.perform(jsonRequest(
            put("/api/v1/media/{id}", mediaId),
            session,
            objectMapper.createObjectNode().put("description", description)
        ));
    }

    private void assertTemplateRecordCounts(long userId) {
        assertEquals(5L, jdbc.queryForObject("SELECT COUNT(*) FROM year_profile WHERE user_id = ?", Long.class, userId));
        assertEquals(1390L, jdbc.queryForObject("SELECT COUNT(*) FROM diary WHERE user_id = ?", Long.class, userId));
        assertEquals(1390L, jdbc.queryForObject("""
            SELECT COUNT(DISTINCT record_date)
            FROM diary
            WHERE user_id = ? AND record_date BETWEEN '2022-09-04' AND '2026-06-24'
            """, Long.class, userId));
        assertEquals(66L, jdbc.queryForObject("SELECT COUNT(*) FROM study_record WHERE user_id = ?", Long.class, userId));
        assertEquals(24L, jdbc.queryForObject("SELECT COUNT(*) FROM important_event WHERE user_id = ?", Long.class, userId));
        assertEquals(1480L, jdbc.queryForObject(
            "SELECT SUM(record_count) FROM timeline_daily_summary WHERE user_id = ?",
            Long.class,
            userId
        ));
    }
}
