package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 文字导出的鉴权、数据归属和响应契约。 */
class TextExportFlowTest extends BaseIntegrationTest {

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
}
