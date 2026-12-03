package cn.mengw21.mylife.web;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;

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

    private String recordFields(String dateField) {
        String fields = "\"title\":\"第一版\",\"" + dateField + "\":\"2026-11-01\"";
        return dateField.equals("studyDate") ? fields + ",\"content\":\"学习内容\"" : fields;
    }
}
