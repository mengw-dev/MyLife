package cn.mengw21.mylife.module.trial;

import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.trial.service.ExpiredTrialCleanupJob;
import cn.mengw21.mylife.module.trial.service.TrialLifecycleService;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
    "mylife.trial.enabled=true",
    "mylife.trial.idle-timeout=45m",
    "mylife.trial.templates[0].key=programmer",
    "mylife.trial.templates[0].name=程序员的一生",
    "mylife.trial.templates[0].user-id=780001",
    "mylife.trial.templates[1].key=teacher",
    "mylife.trial.templates[1].name=教师的一生",
    "mylife.trial.templates[1].user-id=780002",
    "mylife.trial.templates[2].key=college-life",
    "mylife.trial.templates[2].name=大学四年"
})
class TrialFlowTest extends BaseIntegrationTest {

    private static final long PROGRAMMER_ID = 780001L;
    private static final long TEACHER_ID = 780002L;
    private static final String PASSWORD = "pass12345";
    private static final String DIARIES = "/api/v1/diaries";
    private static final String STUDY = "/api/v1/study-records";
    private static final String EVENTS = "/api/v1/events";
    private static final String TRIAL_SESSION = "/api/v1/trial/session";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ExpiredTrialCleanupJob cleanupJob;

    @Autowired
    private TrialLifecycleService lifecycle;

    @BeforeEach
    void prepareTemplates() {
        String passwordHash = passwordEncoder.encode(PASSWORD);
        insertAccount(PROGRAMMER_ID, "trial_programmer", passwordHash, "programmer");
        insertAccount(TEACHER_ID, "trial_teacher", passwordHash, "teacher");
    }

    @Test
    void listsPublicTemplateNamesAndSupportsChoosingOrRandomizing() throws Exception {
        mockMvc.perform(get("/api/v1/trial/templates"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(true))
            .andExpect(jsonPath("$.data.templates.length()").value(2))
            .andExpect(jsonPath("$.data.templates[0].key").value("programmer"))
            .andExpect(jsonPath("$.data.templates[0].userId").doesNotExist());

        mockMvc.perform(post(TRIAL_SESSION)).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(post(TRIAL_SESSION), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"templateKey\":\"unknown\"}"))
            .andExpect(status().isNotFound());
        MockHttpSession guest = enterTrial("teacher");
        assertEquals(TEACHER_ID, templateIdOf(currentUserId(guest)).longValue());
        jdbc.update("""
            INSERT INTO year_profile (user_id, year, title, created_at, updated_at)
            VALUES (?, 2026, '普通模板账号的年度资料', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
            """, TEACHER_ID);
        mockMvc.perform(get("/api/v1/timeline/years/2026").session(guest))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").doesNotExist());

        MockHttpSession random = enterTrial(null);
        assertTrue(Set.of(PROGRAMMER_ID, TEACHER_ID).contains(templateIdOf(currentUserId(random))));
        assertNotEquals(currentUserId(guest), currentUserId(random));

        mockMvc.perform(withCsrf(post(TRIAL_SESSION), fetchCsrfToken()).session(guest))
            .andExpect(status().isConflict());
        mockMvc.perform(withCsrf(put("/api/v1/auth/password"), fetchCsrfToken())
                .session(guest).contentType(MediaType.APPLICATION_JSON)
                .content("{\"oldPassword\":\"pass12345\",\"newPassword\":\"pass56789\"}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void configuredIdRequiresTheMatchingTemplateKeyAndRevokesExistingSessions() throws Exception {
        MockHttpSession guest = enterTrial("programmer");
        jdbc.update("UPDATE t_user SET trial_template_key = NULL WHERE id = ?", PROGRAMMER_ID);

        mockMvc.perform(get("/api/v1/trial/templates"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.templates.length()").value(1))
            .andExpect(jsonPath("$.data.templates[0].key").value("teacher"));
        mockMvc.perform(withCsrf(post(TRIAL_SESSION), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"templateKey\":\"programmer\"}"))
            .andExpect(status().isNotFound());
        mockMvc.perform(get(DIARIES).session(guest)).andExpect(status().isUnauthorized());

        jdbc.update("UPDATE t_user SET trial_template_key = 'wrong-key' WHERE id = ?", PROGRAMMER_ID);
        insertAccount(780003L, "other_programmer", passwordEncoder.encode(PASSWORD), "programmer");
        mockMvc.perform(get("/api/v1/trial/templates"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.templates.length()").value(1));
    }

    @Test
    void onlyListsCollegeTemplateWhenAnAccountHasItsTemplateKey() throws Exception {
        insertAccount(780003L, "college_life", passwordEncoder.encode(PASSWORD), null);

        mockMvc.perform(get("/api/v1/trial/templates"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.templates.length()").value(2));
        mockMvc.perform(withCsrf(post(TRIAL_SESSION), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"templateKey\":\"college-life\"}"))
            .andExpect(status().isNotFound());
    }

    @Test
    void resolvesCollegeTemplateToItsGeneratedIdAndValidatesTheGuestSession() throws Exception {
        User template = new User();
        template.setUsername("trial_college");
        template.setPasswordHash(passwordEncoder.encode(PASSWORD));
        template.setStatus(User.STATUS_ACTIVE);
        template.setTrialTemplateKey("college-life");
        userMapper.insert(template);

        MockHttpSession author = loginTemplate("trial_college");
        long diaryId = createRecord(author, DIARIES, diary("第一次进宿舍", "2022-09-04"));
        mockMvc.perform(get("/api/v1/trial/templates"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.templates.length()").value(3))
            .andExpect(jsonPath("$.data.templates[2].key").value("college-life"))
            .andExpect(jsonPath("$.data.templates[2].userId").doesNotExist());

        MockHttpSession guest = enterTrial("college-life");
        assertEquals(template.getId(), templateIdOf(currentUserId(guest)));
        assertTitle(guest, DIARIES, diaryId, "第一次进宿舍");

        jdbc.update("UPDATE t_user SET trial_template_key = NULL WHERE id = ?", template.getId());
        mockMvc.perform(get(DIARIES).session(guest)).andExpect(status().isUnauthorized());
    }

    @Test
    void keepsFoldedPagesPrivateAndFollowsTemplateEdits() throws Exception {
        MockHttpSession template = loginTemplate();
        long original = createRecord(template, DIARIES, diary("旧页", "2023-01-01"));
        MockHttpSession reader = enterTrial("programmer");
        String book = "/api/v1/yearbook";
        mockMvc.perform(withCsrf(put(book + "/bookmarks/diary/{id}", original), fetchCsrfToken())
                .session(reader).param("folded", "true"))
            .andExpect(status().isOk());
        updateRecord(reader, DIARIES, original, withDiaryVersion(diary("改过的页", "2024-01-01"), 0));
        mockMvc.perform(get(book + "/bookmarks").session(reader))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].title").value("改过的页"));
        mockMvc.perform(get(book + "/bookmarks").session(template))
            .andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(get(book + "/memories").param("random", "true").session(reader))
            .andExpect(jsonPath("$.data[0]").value("2024-01-01"));
    }

    @Test
    void updatesOnePrivateDiaryCopyAndKeepsTheTemplateIdInDetailsAndLists() throws Exception {
        MockHttpSession template = loginTemplate();
        long original = createRecord(template, DIARIES, diary("模板原文", "2025-04-01"));
        long untouched = createRecord(template, DIARIES, diary("未改动日记", "2025-04-02"));
        MockHttpSession a = enterTrial("programmer");
        MockHttpSession b = enterTrial("programmer");
        long userA = currentUserId(a);
        assertEquals(0, count("SELECT COUNT(*) FROM diary WHERE user_id = ?", userA));

        updateRecord(a, DIARIES, original, withDiaryVersion(diary("A 的第一次修改", "2025-05-01"), 0));
        updateRecord(a, DIARIES, original, withDiaryVersion(diary("A 的第二次修改", "2025-05-01"), 1));
        mockMvc.perform(get("/api/v1/timeline/page-index").session(a).param("types", "diary"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.dates.length()").value(2))
            .andExpect(jsonPath("$.data.matchingDates[0]").value("2025-04-02"))
            .andExpect(jsonPath("$.data.matchingDates[1]").value("2025-05-01"));
        mockMvc.perform(get("/api/v1/timeline/page-index").session(b))
            .andExpect(jsonPath("$.data.dates[0]").value("2025-04-01"));
        assertTitle(a, DIARIES, original, "A 的第二次修改");
        assertTitle(b, DIARIES, original, "模板原文");
        assertTitle(template, DIARIES, original, "模板原文");
        Long copyId = jdbc.queryForObject("""
            SELECT copied_record_id
            FROM trial_record_override
            WHERE trial_user_id = ? AND record_type = 'diary' AND template_record_id = ?
            """, Long.class, userA, original);
        assertNotEquals(original, copyId);
        assertEquals(1, count("SELECT COUNT(*) FROM diary WHERE user_id = ?", userA));
        mockMvc.perform(get(DIARIES + "/{id}", copyId).session(b)).andExpect(status().isNotFound());

        mockMvc.perform(get(DIARIES).session(a).param("ownedOnly", "true").param("pageSize", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(original)));
        mockMvc.perform(get(DIARIES).session(b).param("ownedOnly", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(get(DIARIES).session(a).param("keyword", "第二次").param("pageSize", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(original)));
        mockMvc.perform(get(DIARIES).session(a).param("pageSize", "1").param("page", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(2))
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(untouched)));

        deleteRecord(a, DIARIES, original);
        mockMvc.perform(get(DIARIES + "/{id}", original).session(a)).andExpect(status().isNotFound());
        assertTitle(b, DIARIES, original, "模板原文");
        assertEquals(0, count("SELECT COUNT(*) FROM diary WHERE user_id = ?", userA));
        long newId = createRecord(a, DIARIES, diary("A 新增的日记", "2025-04-01"));
        assertTitle(a, DIARIES, newId, "A 新增的日记");
        mockMvc.perform(get(DIARIES + "/{id}", newId).session(b)).andExpect(status().isNotFound());

        mockMvc.perform(withCsrf(post("/api/v1/auth/logout"), fetchCsrfToken()).session(a))
            .andExpect(status().isOk());
        assertEquals(0, count("SELECT COUNT(*) FROM t_user WHERE id = ?", userA));
        assertEquals(0, count("SELECT COUNT(*) FROM trial_record_override WHERE trial_user_id = ?", userA));
        assertEquals(0, count("SELECT COUNT(*) FROM diary WHERE user_id = ?", userA));
        MockHttpSession fresh = enterTrial("programmer");
        assertNotEquals(userA, currentUserId(fresh));
        assertTitle(fresh, DIARIES, original, "模板原文");
    }

    @Test
    void noteLinksUseTheSameStudyIdAsTheTrialDetail() throws Exception {
        long original = createRecord(loginTemplate(), STUDY, """
            {"title":"模板学习","content":"正文","studyDate":"2025-04-01"}
            """);
        MockHttpSession visitor = enterTrial("programmer");
        long category = createRecord(visitor, "/api/v1/knowledge/categories", """
            {"name":"课程"}
            """);
        long note = createRecord(visitor, "/api/v1/knowledge/notes", """
            {"title":"课堂笔记","contentMarkdown":"正文","categoryId":"%d"}
            """.formatted(category));
        updateRecord(visitor, STUDY, original, """
            {"expectedVersion":0,"title":"课后复习","content":"正文","studyDate":"2025-04-01","noteId":"%d"}
            """.formatted(note));

        mockMvc.perform(get("/api/v1/knowledge/notes/{id}/study-records", note).session(visitor))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].id").value(Long.toString(original)));
        assertTitle(visitor, STUDY, original, "课后复习");
    }

    @Test
    void overlaysStudyAndEventsInListsAndEveryTimelineLevel() throws Exception {
        MockHttpSession template = loginTemplate();
        long study = createRecord(template, STUDY, "{\"title\":\"模板学习\",\"content\":\"学习正文\",\"studyDate\":\"2025-04-01\"}");
        long event = createRecord(template, EVENTS, "{\"title\":\"模板事件\",\"eventDate\":\"2025-04-01\"}");
        MockHttpSession a = enterTrial("programmer");
        MockHttpSession b = enterTrial("programmer");
        updateRecord(a, STUDY, study, "{\"expectedVersion\":0,\"title\":\"A 的学习\",\"content\":\"学习正文\",\"studyDate\":\"2025-05-03\"}");
        updateRecord(a, EVENTS, event, "{\"expectedVersion\":0,\"title\":\"A 的事件\",\"eventDate\":\"2025-05-03\"}");
        assertTitle(a, STUDY, study, "A 的学习");
        assertTitle(b, STUDY, study, "模板学习");
        assertTitle(a, EVENTS, event, "A 的事件");
        assertTitle(template, EVENTS, event, "模板事件");

        mockMvc.perform(get(STUDY).session(a).param("keyword", "A 的学习"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(study)));
        mockMvc.perform(get(EVENTS).session(a))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(event)));

        mockMvc.perform(get("/api/v1/timeline/bounds").session(a))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.firstDate").value("2025-05-03"));
        mockMvc.perform(get("/api/v1/timeline/years").session(a))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].studyCount").value(1));
        mockMvc.perform(get("/api/v1/timeline/years/2025").session(a))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.months[4].eventCount").value(1));
        mockMvc.perform(get("/api/v1/timeline/months/2025/5").session(a))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.days[0].preview.id").value(Long.toString(event)));
        mockMvc.perform(get("/api/v1/timeline/days/2025-05-03").session(a))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.counts.studyCount").value(1))
            .andExpect(jsonPath("$.data.events[0].id").value(Long.toString(event)));
        mockMvc.perform(get("/api/v1/timeline/records").session(a))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(get("/api/v1/search").session(a).param("q", "A 的"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2));

        deleteRecord(a, EVENTS, event);
        mockMvc.perform(get("/api/v1/timeline/days/2025-05-03").session(a))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.counts.eventCount").value(0));
        deleteRecord(b, STUDY, study);
        mockMvc.perform(get(STUDY + "/{id}", study).session(b)).andExpect(status().isNotFound());
        assertTitle(template, STUDY, study, "模板学习");
    }

    @Test
    void scansPastAnUndeletedTrialWithAnIdenticalExpiry() throws Exception {
        long first = currentUserId(enterTrial("programmer"));
        long second = currentUserId(enterTrial("teacher"));
        LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        jdbc.update("UPDATE t_user SET trial_expires_at = ? WHERE id IN (?, ?)", cutoff, first, second);

        var batch = lifecycle.findExpiredTrials(cutoff, null, 1);
        assertEquals(first, batch.getFirst().userId());
        var next = lifecycle.findExpiredTrials(cutoff, batch.getFirst(), 1);
        assertEquals(second, next.getFirst().userId());
        assertTrue(lifecycle.findExpiredTrials(cutoff, next.getFirst(), 1).isEmpty());
    }

    @Test
    void renewsOnRecordAccessAndDeletesExpiredTrialData() throws Exception {
        MockHttpSession a = enterTrial("programmer");
        assertEquals(45 * 60, a.getMaxInactiveInterval());
        long userId = currentUserId(a);
        createRecord(a, DIARIES, diary("体验日记", "2025-04-01"));
        long photo = uploadPng(a);
        LocalDateTime soon = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(1).withNano(0);
        jdbc.update("UPDATE t_user SET trial_expires_at = ? WHERE id = ?", soon, userId);

        currentUserId(a);
        mockMvc.perform(get("/api/v1/media/{id}/thumbnail", photo).session(a)).andExpect(status().isOk());
        assertEquals(soon, expiryOf(userId));
        mockMvc.perform(get(DIARIES).session(a)).andExpect(status().isOk());
        assertTrue(expiryOf(userId).isAfter(soon.plusMinutes(40)));

        jdbc.update("UPDATE t_user SET trial_expires_at = ? WHERE id = ?", soon.minusHours(1), userId);
        mockMvc.perform(get(DIARIES).session(a)).andExpect(status().isUnauthorized());
        cleanupJob.cleanExpiredTrials();
        assertEquals(0, count("SELECT COUNT(*) FROM t_user WHERE id = ?", userId));
        assertEquals(0, count("SELECT COUNT(*) FROM diary WHERE user_id = ?", userId));
        assertEquals(2, count("SELECT COUNT(*) FROM t_user WHERE id IN (?, ?)", PROGRAMMER_ID, TEACHER_ID));
    }

    @Test
    void serializesConcurrentFirstWritesForTheSameTemplateDiary() throws Exception {
        long original = createRecord(loginTemplate(), DIARIES, diary("模板", "2025-04-01"));
        MockHttpSession guest = enterTrial("programmer");
        long userId = currentUserId(guest);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> {
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return editTemplateDiary(guest, original, "第一份修改");
            });
            var second = executor.submit(() -> {
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return editTemplateDiary(guest, original, "第二份修改");
            });
            start.countDown();
            assertEquals(Set.of(200, 409), Set.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)));
        }
        assertEquals(1, count("SELECT COUNT(*) FROM diary WHERE user_id = ?", userId));
        assertEquals(1, count("SELECT COUNT(*) FROM trial_record_override WHERE trial_user_id = ?", userId));
    }

    private int editTemplateDiary(MockHttpSession guest, long original, String title) throws Exception {
        String request = withDiaryVersion(diary(title, "2025-04-01"), 0);
        return mockMvc.perform(withCsrf(put(DIARIES + "/{id}", original), fetchCsrfToken())
                .session(guest).contentType(MediaType.APPLICATION_JSON).content(request))
            .andReturn().getResponse().getStatus();
    }

    private void insertAccount(long id, String username, String hash, String templateKey) {
        jdbc.update("""
            INSERT INTO t_user (id, username, password_hash, trial_template_key, status, created_at, updated_at)
            VALUES (?, ?, ?, ?, 1, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
            """, id, username, hash, templateKey);
    }

    private MockHttpSession loginTemplate() throws Exception {
        return loginTemplate("trial_programmer");
    }

    private MockHttpSession loginTemplate(String username) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post("/api/v1/auth/login"), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, PASSWORD))))
            .andExpect(status().isOk())
            .andReturn();
        return sessionFrom(result);
    }

    private MockHttpSession enterTrial(String templateKey) throws Exception {
        String body = templateKey == null ? "{}" : "{\"templateKey\":\"" + templateKey + "\"}";
        MvcResult result = mockMvc.perform(withCsrf(post(TRIAL_SESSION), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.trial").value(true))
            .andReturn();
        return sessionFrom(result);
    }

    private MockHttpSession sessionFrom(MvcResult result) {
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    private Long templateIdOf(long userId) {
        return jdbc.queryForObject("SELECT trial_template_user_id FROM t_user WHERE id = ?", Long.class, userId);
    }

    private LocalDateTime expiryOf(long userId) {
        return jdbc.queryForObject("SELECT trial_expires_at FROM t_user WHERE id = ?", LocalDateTime.class, userId);
    }

    private int count(String sql, Object... parameters) {
        return jdbc.queryForObject(sql, Integer.class, parameters);
    }

    private String diary(String title, String date) {
        return "{\"title\":\"" + title + "\",\"content\":\"正文\",\"recordDate\":\"" + date + "\"}";
    }

    private long createRecord(MockHttpSession session, String path, String body) throws Exception {
        String json = mockMvc.perform(withCsrf(post(path), fetchCsrfToken())
                .session(session).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return idOf(json, "$.data.id");
    }

    private void updateRecord(MockHttpSession session, String path, long id, String body) throws Exception {
        mockMvc.perform(withCsrf(put(path + "/{id}", id), fetchCsrfToken())
                .session(session).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk());
    }

    private void assertTitle(MockHttpSession session, String path, long id, String title) throws Exception {
        mockMvc.perform(get(path + "/{id}", id).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(Long.toString(id)))
            .andExpect(jsonPath("$.data.title").value(title));
    }

    private void deleteRecord(MockHttpSession session, String path, long id) throws Exception {
        mockMvc.perform(withCsrf(delete(path + "/{id}", id), fetchCsrfToken()).session(session))
            .andExpect(status().isOk());
    }
}
