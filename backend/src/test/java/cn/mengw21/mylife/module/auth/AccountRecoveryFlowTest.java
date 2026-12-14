package cn.mengw21.mylife.module.auth;

import cn.mengw21.mylife.security.LoginAttemptLimiter;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountRecoveryFlowTest extends BaseIntegrationTest {

    @Autowired LoginAttemptLimiter loginAttempts;
    @Autowired JdbcTemplate jdbc;

    private static final String OLD_PASSWORD = "OldPassword123";
    private static final String NEW_PASSWORD = "NewPassword456";
    private static final String ISSUE_CODE = "/api/v1/account/recovery-code";
    private static final String RESET_PASSWORD = "/api/v1/auth/password/reset";

    @Test
    void replacesCodesAndInvalidatesTheOldSessionAfterReset() throws Exception {
        String username = randomUsername();
        MockHttpSession session = registerAndLogin(username, OLD_PASSWORD);

        mockMvc.perform(post(RESET_PASSWORD)).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(post(ISSUE_CODE), fetchCsrfToken()).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("password", "wrong-password"))))
            .andExpect(status().isBadRequest());

        String first = issueCode(session);
        String second = issueCode(session);
        assertNotEquals(first, second);
        for (int i = 0; i < 5; i++) {
            loginAttempts.recordFailure(username);
        }
        assertEquals(400, reset(username, first));
        assertTrue(loginAttempts.isBlocked(username));
        assertEquals(200, reset(username, second));
        assertFalse(loginAttempts.isBlocked(username));
        assertEquals(400, reset(username, second));
        assertEquals(1L, jdbc.queryForObject(
            "SELECT session_version FROM t_user WHERE username = ?", Long.class, username
        ));
        mockMvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isUnauthorized());
        expectLogin(username, OLD_PASSWORD, 401);
        expectLogin(username, NEW_PASSWORD, 200);
    }

    @Test
    void recoveryCodeCanOnlyBeConsumedOnceAcrossConcurrentRequests() throws Exception {
        String username = randomUsername();
        String code = issueCode(registerAndLogin(username, OLD_PASSWORD));
        var start = new CountDownLatch(1);
        try (var executor = Executors.newCachedThreadPool()) {
            var first = executor.submit(() -> {
                start.await();
                return reset(username, code);
            });
            var second = executor.submit(() -> {
                start.await();
                return reset(username, code);
            });
            start.countDown();
            assertEquals(Set.of(200, 400), Set.copyOf(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS))));
        }
    }

    private String issueCode(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(withCsrf(post(ISSUE_CODE), fetchCsrfToken()).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("password", OLD_PASSWORD))))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.recoveryCode").isString())
            .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsByteArray()).at("/data/recoveryCode").asText();
    }

    private int reset(String username, String code) throws Exception {
        return mockMvc.perform(withCsrf(post(RESET_PASSWORD), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of(
                    "username", username,
                    "recoveryCode", code,
                    "newPassword", NEW_PASSWORD
                ))))
            .andReturn().getResponse().getStatus();
    }

    private void expectLogin(String username, String password, int expectedStatus) throws Exception {
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("username", username, "password", password))))
            .andExpect(status().is(expectedStatus));
    }
}
