package cn.mengw21.mylife.module.auth;

import cn.mengw21.mylife.module.auth.dto.RegisterRequest;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
    "mylife.registration-invite-required=true",
    "mylife.registration-invite-code=isolated-integration-invite-only"
})
class InviteRegistrationFlowTest extends BaseIntegrationTest {

    @Test
    void registrationRequiresValidInviteWhenConfigured() throws Exception {
        mockMvc.perform(get("/api/v1/auth/registration"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(true))
            .andExpect(jsonPath("$.data.inviteRequired").value(true));

        registerWithoutLogin(null, 403);
        registerWithoutLogin("wrong-code", 403);
        registerWithoutLogin("isolated-integration-invite-only", 201);
    }

    private void registerWithoutLogin(String inviteCode, int expectedStatus) throws Exception {
        mockMvc.perform(withCsrf(post("/api/v1/auth/register"), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new RegisterRequest(
                    randomUsername(), "password123", null, null, inviteCode
                ))))
            .andExpect(status().is(expectedStatus));
    }
}
