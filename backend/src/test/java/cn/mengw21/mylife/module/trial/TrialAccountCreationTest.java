package cn.mengw21.mylife.module.trial;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.trial.service.TrialAccountService;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TrialAccountCreationTest extends BaseIntegrationTest {

    private static final Duration IDLE_TIMEOUT = Duration.ofMinutes(30);

    @Autowired
    private TrialAccountService trialAccountService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void createsIndependentAccountsForTheSameTemplateWithoutCopyingRecords() throws Exception {
        var templateSession = registerAndLogin(randomUsername(), "pass12345");
        long templateUserId = currentUserId(templateSession);
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken())
                .session(templateSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "title": "模板日记",
                        "content": "这篇日记用于验证进入体验时尚未复制。",
                        "recordDate": "2026-11-29"
                    }
                    """))
            .andExpect(status().isCreated());

        LocalDateTime beforeCreation = LocalDateTime.now(ZoneOffset.UTC);
        long userAId = trialAccountService.createTrialAccount(templateUserId, IDLE_TIMEOUT);
        long userBId = trialAccountService.createTrialAccount(templateUserId, IDLE_TIMEOUT);
        LocalDateTime afterCreation = LocalDateTime.now(ZoneOffset.UTC);

        assertNotEquals(userAId, userBId);
        User userA = userMapper.selectById(userAId);
        User userB = userMapper.selectById(userBId);
        assertNotNull(userA);
        assertNotNull(userB);
        assertNotEquals(userA.getUsername(), userB.getUsername());
        // DATETIME(3) 按毫秒存储，比较时为数据库舍入留出一毫秒。
        LocalDateTime earliestExpiry = beforeCreation.plus(IDLE_TIMEOUT).truncatedTo(ChronoUnit.MILLIS);
        LocalDateTime latestExpiry = afterCreation.plus(IDLE_TIMEOUT).truncatedTo(ChronoUnit.MILLIS)
            .plus(1, ChronoUnit.MILLIS);
        for (User trialUser : new User[]{userA, userB}) {
            assertEquals(templateUserId, trialUser.getTrialTemplateUserId());
            assertEquals(User.STATUS_ACTIVE, trialUser.getStatus());
            LocalDateTime expiry = trialUser.getTrialExpiresAt();
            assertNotNull(expiry);
            assertTrue(!expiry.isBefore(earliestExpiry) && !expiry.isAfter(latestExpiry));
        }

        assertEquals(0, jdbc.queryForObject(
            "SELECT COUNT(*) FROM diary WHERE user_id IN (?, ?)", Integer.class, userAId, userBId
        ));
        assertEquals(0, jdbc.queryForObject(
            "SELECT COUNT(*) FROM trial_record_override WHERE trial_user_id IN (?, ?)",
            Integer.class, userAId, userBId
        ));
    }

    @Test
    void rejectsMissingTemplate() {
        assertTemplateUnavailable(0L, 0);
    }

    @Test
    void rejectsDisabledTemplate() throws Exception {
        long templateUserId = currentUserId(registerAndLogin(randomUsername(), "pass12345"));
        jdbc.update("UPDATE t_user SET status = ? WHERE id = ?", User.STATUS_DISABLED, templateUserId);

        assertTemplateUnavailable(templateUserId, 0);
    }

    @Test
    void rejectsTrialAccountAsTemplate() throws Exception {
        long templateUserId = currentUserId(registerAndLogin(randomUsername(), "pass12345"));
        long trialUserId = trialAccountService.createTrialAccount(templateUserId, IDLE_TIMEOUT);

        assertTemplateUnavailable(trialUserId, 1);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rejectsNonPositiveIdleTimeout(long minutes) throws Exception {
        long templateUserId = currentUserId(registerAndLogin(randomUsername(), "pass12345"));

        assertThrows(IllegalArgumentException.class,
            () -> trialAccountService.createTrialAccount(templateUserId, Duration.ofMinutes(minutes)));
        assertTrialAccountCount(0);
    }

    private void assertTemplateUnavailable(long templateUserId, int expectedTrialCount) {
        BusinessException exception = assertThrows(BusinessException.class,
            () -> trialAccountService.createTrialAccount(templateUserId, IDLE_TIMEOUT));

        assertEquals(ApiResponse.NOT_FOUND, exception.getCode());
        assertTrialAccountCount(expectedTrialCount);
    }

    private void assertTrialAccountCount(int expectedCount) {
        assertEquals(expectedCount, jdbc.queryForObject(
            "SELECT COUNT(*) FROM t_user WHERE trial_template_user_id IS NOT NULL", Integer.class
        ));
    }
}
