package cn.mengw21.mylife.module.trash;

import cn.mengw21.mylife.module.trash.service.DeletedRecordService;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeletedRecordFlowTest extends BaseIntegrationTest {

    private static final String ROOT = "/api/v1/";
    private static final String TRASH = ROOT + "deleted-records";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DeletedRecordService trash;

    @ParameterizedTest
    @ValueSource(strings = {"diaries", "study-records", "events", "knowledge/notes"})
    void deleteAndRestoreOriginalRecord(String resource) throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        var other = registerAndLogin(randomUsername(), "pass12345");
        long photo = uploadPng(owner);
        String key = UUID.randomUUID().toString();
        String body = switch (resource) {
            case "diaries" -> diaryJson("2026-10-03", List.of(photo)).replace("{", "{\"weatherCode\":\"FOG\",");
            case "study-records" -> "{\"content\":\"理解\",\"studyDate\":\"2026-10-03\"}";
            case "events" -> "{\"title\":\"事件\",\"eventDate\":\"2026-10-03\",\"mediaIds\":[" + photo + "]}";
            default -> {
                long category = create(owner, "knowledge/categories", "{\"name\":\"课程\"}", key);
                yield "{\"title\":\"笔记\",\"contentMarkdown\":\"正文\",\"categoryId\":" + category + ",\"mediaIds\":[" + photo + "]}";
            }
        };
        long id = create(owner, resource, body, key);
        String detail = ROOT + resource + "/" + id;
        long removed = remove(owner, detail);
        mockMvc.perform(get(detail).session(owner)).andExpect(status().isNotFound());
        mockMvc.perform(get(TRASH).session(other)).andExpect(jsonPath("$.data.total").value(0));
        perform(other, post(TRASH + "/" + removed + "/restore"), 404);
        perform(other, delete(TRASH + "/" + removed), 404);
        if (resource.equals("knowledge/notes")) {
            long category = jdbc.queryForObject("SELECT id FROM knowledge_category WHERE user_id = ?", Long.class, currentUserId(owner));
            perform(owner, delete(ROOT + "knowledge/categories/" + category), 200);
        }
        mockMvc.perform(withCsrf(post(TRASH + "/" + removed + "/restore"), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.missingMediaCount").value(0))
            .andExpect(jsonPath("$.data.categoryChanged").value(resource.equals("knowledge/notes")));
        var restored = mockMvc.perform(get(detail).session(owner)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.version").value(1));
        if (resource.equals("diaries")) {
            restored.andExpect(jsonPath("$.data.weatherCode").value("FOG"));
        }
        if (!resource.equals("study-records")) {
            restored.andExpect(jsonPath("$.data.mediaIds[0]").value(Long.toString(photo)));
        }
        if (!resource.equals("knowledge/notes")) {
            assertThat(create(owner, resource, body, key)).isEqualTo(id);
            assertThat(jdbc.queryForObject("SELECT record_count FROM timeline_daily_summary WHERE user_id = ?",
                Long.class, currentUserId(owner))).isEqualTo(1L);
        }
        perform(owner, post(TRASH + "/" + removed + "/restore"), 404);
        int conflictCode = switch (resource) {
            case "diaries" -> 40902;
            case "knowledge/notes" -> 40903;
            default -> 40905;
        };
        mockMvc.perform(withCsrf(delete(detail), fetchCsrfToken()).session(owner).param("expectedVersion", "0"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(conflictCode));
        mockMvc.perform(get(detail).session(owner)).andExpect(jsonPath("$.data.version").value(1));
        mockMvc.perform(get(TRASH).session(owner)).andExpect(jsonPath("$.data.total").value(0));
        long again = remove(owner, detail + "?expectedVersion=1");
        perform(owner, delete(TRASH + "/" + again), 200);
        perform(owner, post(TRASH + "/" + again + "/restore"), 404);
    }

    @Test
    void reportsMissingPhotoOnRestore() throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        long photo = uploadPng(owner);
        long id = create(owner, "diaries", diaryJson("2026-08-01", List.of(photo)), UUID.randomUUID().toString());
        long removed = remove(owner, ROOT + "diaries/" + id);
        perform(owner, delete(ROOT + "media/" + photo), 200);
        mockMvc.perform(withCsrf(post(TRASH + "/" + removed + "/restore"), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.missingMediaCount").value(1))
            .andExpect(jsonPath("$.data.categoryChanged").value(false));
    }

    @Test
    void restoresOnlyUnchangedReferencesAndPurgesExpiredItems() throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        long id = createDiary(owner, "2026-10-03", List.of());
        String body = "{\"title\":\"事件\",\"eventDate\":\"2026-10-03\",\"diaryId\":" + id + "}";
        long unchanged = create(owner, "events", body, UUID.randomUUID().toString());
        long changed = create(owner, "events", body, UUID.randomUUID().toString());
        String detail = ROOT + "diaries/" + id;
        long removed = remove(owner, detail);
        jdbc.update("UPDATE important_event SET version = version + 1 WHERE id = ?", changed);
        perform(owner, post(TRASH + "/" + removed + "/restore"), 200);
        mockMvc.perform(get(ROOT + "events/" + unchanged).session(owner)).andExpect(jsonPath("$.data.diaryId").value(Long.toString(id)));
        mockMvc.perform(get(ROOT + "events/" + changed).session(owner)).andExpect(jsonPath("$.data.diaryId").doesNotExist());
        long expired = remove(owner, detail);
        jdbc.update("UPDATE deleted_record SET expires_at = UTC_TIMESTAMP(3) WHERE id = ?", expired);
        mockMvc.perform(get(TRASH).session(owner)).andExpect(jsonPath("$.data.total").value(0));
        perform(owner, post(TRASH + "/" + expired + "/restore"), 404);
        trash.purgeExpired();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM deleted_record WHERE id = ?", Long.class, expired)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void restoresRelatedRecordsInEitherOrder(boolean parentFirst) throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        long userId = currentUserId(owner);
        long diary = createDiary(owner, "2026-10-03", List.of());
        String body = "{\"title\":\"事件\",\"eventDate\":\"2026-10-03\",\"diaryId\":" + diary + "}";
        long event = create(owner, "events", body, UUID.randomUUID().toString());
        perform(owner, delete(ROOT + "diaries/" + diary), 200);
        perform(owner, delete(ROOT + "events/" + event), 200);
        String lookup = "SELECT id FROM deleted_record WHERE user_id = ? AND record_type = ?";
        long parent = jdbc.queryForObject(lookup, Long.class, userId, "DIARY");
        long child = jdbc.queryForObject(lookup, Long.class, userId, "EVENT");
        perform(owner, post(TRASH + "/" + (parentFirst ? parent : child) + "/restore"), 200);
        perform(owner, post(TRASH + "/" + (parentFirst ? child : parent) + "/restore"), 200);
        mockMvc.perform(get(ROOT + "events/" + event).session(owner))
            .andExpect(jsonPath("$.data.diaryId").value(Long.toString(diary)));
    }

    private long create(MockHttpSession session, String resource, String body, String key) throws Exception {
        var result = mockMvc.perform(withCsrf(post(ROOT + resource), fetchCsrfToken()).session(session)
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andReturn();
        return idOf(result.getResponse().getContentAsString(), "$.data.id");
    }

    private long remove(MockHttpSession session, String detail) throws Exception {
        perform(session, delete(detail), 200);
        var result = mockMvc.perform(get(TRASH).session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1)).andReturn();
        return idOf(result.getResponse().getContentAsString(), "$.data.records[0].id");
    }

    private void perform(MockHttpSession session, MockHttpServletRequestBuilder request, int expected) throws Exception {
        mockMvc.perform(withCsrf(request, fetchCsrfToken()).session(session)).andExpect(status().is(expected));
    }
}
