package cn.mengw21.mylife.module.diary;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DiaryCreationFlowTest extends BaseIntegrationTest {

    private static final String DIARIES = "/api/v1/diaries";

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void concurrentRetriesReturnOneDiaryAndOneSetOfLinks() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        long userId = currentUserId(session);
        long photo = uploadPng(session);
        String body = diaryJson("2026-11-01", List.of(photo));
        String key = UUID.randomUUID().toString();
        var start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            Callable<Long> save = () -> {
                start.await();
                return savedId(session, key, body);
            };
            var first = workers.submit(save);
            var second = workers.submit(save);
            start.countDown();
            long id = first.get(10, TimeUnit.SECONDS);
            assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(id);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM diary_media WHERE diary_id = ?", Long.class, id))
                .isEqualTo(1L);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM diary WHERE user_id = ?", Long.class, userId))
            .isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT record_count FROM timeline_daily_summary WHERE user_id = ?", Long.class, userId))
            .isEqualTo(1L);
    }

    @Test
    void receiptSurvivesEditsAndDeletionAndIsScopedToItsAccount() throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        var other = registerAndLogin(randomUsername(), "pass12345");
        String key = UUID.randomUUID().toString();
        String original = diaryJson("2026-11-01", List.of());
        String changed = diaryJson("2026-11-02", List.of());
        long id = savedId(owner, key, original);
        mockMvc.perform(withCsrf(put(DIARIES + "/{id}", id), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(withDiaryVersion(changed, 0)))
            .andExpect(status().isOk());
        assertThat(savedId(owner, key, original)).isEqualTo(id);
        create(owner, key, changed).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40904));
        assertThat(savedId(owner, UUID.randomUUID().toString(), original)).isNotEqualTo(id);
        assertThat(savedId(other, key, original)).isNotEqualTo(id);
        mockMvc.perform(withCsrf(delete(DIARIES + "/{id}", id), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        create(owner, key, original).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40904));
    }

    @Test
    void failedCreationDoesNotReserveItsKey() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        String key = UUID.randomUUID().toString();
        String body = diaryJson("2026-11-01", List.of());
        create(session, "invalid", body).andExpect(status().isBadRequest());
        create(session, key, diaryJson("2026-11-01", List.of(999999999L))).andExpect(status().isNotFound());
        assertThat(savedId(session, key, body)).isPositive();
    }

    private long savedId(MockHttpSession session, String key, String body) throws Exception {
        var result = create(session, key, body).andExpect(status().isCreated()).andReturn();
        return idOf(result.getResponse().getContentAsString(), "$.data.id");
    }

    private ResultActions create(MockHttpSession session, String key, String body) throws Exception {
        return mockMvc.perform(withCsrf(post(DIARIES), fetchCsrfToken()).session(session)
            .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
