package cn.mengw21.mylife.module.trial;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "mylife.trial.enabled=false")
class TrialDisabledTest extends BaseIntegrationTest {

    @Test
    void disabledTrialHidesTemplatesAndRejectsSessionCreation() throws Exception {
        mockMvc.perform(get("/api/v1/trial/templates"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(false))
            .andExpect(jsonPath("$.data.templates").isEmpty());
        mockMvc.perform(withCsrf(post("/api/v1/trial/session"), fetchCsrfToken()))
            .andExpect(status().isForbidden());
    }
}
