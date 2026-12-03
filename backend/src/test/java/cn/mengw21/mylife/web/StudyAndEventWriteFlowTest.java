package cn.mengw21.mylife.web;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudyAndEventWriteFlowTest extends BaseIntegrationTest {

    @ParameterizedTest
    @CsvSource({"study-records,studyDate", "events,eventDate"})
    void outdatedDraftCannotOverwriteAcceptedEdit(String resource, String dateField) throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        var csrf = fetchCsrfToken();
        String path = "/api/v1/" + resource;
        String fields = recordFields(dateField);
        var created = mockMvc.perform(withCsrf(post(path), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON).content("{" + fields + "}"))
            .andExpect(status().isCreated()).andReturn();
        long id = idOf(created.getResponse().getContentAsString(), "$.data.id");
        String detail = path + "/" + id;
        mockMvc.perform(withCsrf(put(detail), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON).content("{" + fields + "}"))
            .andExpect(status().isBadRequest());
        String edit = "{\"expectedVersion\":0," + fields + "}";
        mockMvc.perform(withCsrf(put(detail), csrf).session(session).contentType(MediaType.APPLICATION_JSON).content(edit))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(put(detail), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(edit.replace("第一版", "旧草稿")))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40905));
        mockMvc.perform(get(detail).session(session))
            .andExpect(jsonPath("$.data.version").value(1)).andExpect(jsonPath("$.data.title").value("第一版"));
    }

    @ParameterizedTest
    @CsvSource({"study-records,studyDate", "events,eventDate"})
    void concurrentCreationRetriesShareOneRecord(String resource, String dateField) throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        var csrf = fetchCsrfToken();
        String path = "/api/v1/" + resource;
        String body = "{" + recordFields(dateField) + "}";
        String key = UUID.randomUUID().toString();
        var start = new CountDownLatch(1);
        Callable<Long> create = () -> {
            start.await();
            var result = mockMvc.perform(withCsrf(post(path), csrf).session(session)
                    .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
            return idOf(result.getResponse().getContentAsString(), "$.data.id");
        };
        long id;
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(create);
            var second = workers.submit(create);
            start.countDown();
            id = first.get(10, TimeUnit.SECONDS);
            assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(id);
        }
        mockMvc.perform(get(path).session(session)).andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(withCsrf(post(path), csrf).session(session)
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body.replace("第一版", "另存")))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40906));
        mockMvc.perform(withCsrf(delete(path + "/" + id), csrf).session(session)).andExpect(status().isOk());
        mockMvc.perform(withCsrf(post(path), csrf).session(session)
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40906));
        mockMvc.perform(get(path).session(session)).andExpect(jsonPath("$.data.total").value(0));
    }

    private String recordFields(String dateField) {
        String fields = "\"title\":\"第一版\",\"" + dateField + "\":\"2026-11-01\"";
        return dateField.equals("studyDate") ? fields + ",\"content\":\"学习内容\"" : fields;
    }
}
