package cn.mengw21.mylife.module.auth;

import cn.mengw21.mylife.module.auth.dto.ChangePasswordRequest;
import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.module.auth.dto.RegisterRequest;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.media.service.MediaStorageService;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证全链路集成测试：注册 → 登录 → me → 改密 → 退出 + 注销账号（对齐《02-API接口文档》第 2 节）
 */
class AuthFlowTest extends BaseIntegrationTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired MediaStorageService mediaStorage;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoSpyBean AuthenticationManager authenticationManager;
    @MockitoSpyBean AccountWriteLock accountWriteLock;

    @Test
    void stalePageCannotWriteToTheReplacementSession() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        long current = currentUserId(session);
        mockMvc.perform(withCsrf(put("/api/v1/account/nickname"), fetchCsrfToken())
                .session(session)
                .header("X-MyLife-User-Id", Long.toString(current + 1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nickname":"旧窗口"}
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(40909));
        mockMvc.perform(get("/api/v1/auth/me").session(session)
                .header("X-MyLife-User-Id", Long.toString(current)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(Long.toString(current)));
    }

    @Test
    void loginCannotEstablishSessionFromAnOutdatedPasswordSnapshot() throws Exception {
        String username = randomUsername();
        var session = registerAndLogin(username, "pass12345");
        var csrf = fetchCsrfToken();
        var authenticated = new CountDownLatch(1);
        var allowSessionCreation = new CountDownLatch(1);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            authenticated.countDown();
            assertTrue(allowSessionCreation.await(10, SECONDS));
            return result;
        }).when(authenticationManager).authenticate(any(Authentication.class));

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var login = executor.submit(() -> mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "pass12345"))))
                .andExpect(status().isUnauthorized())
                .andExpect(result -> assertTrue(result.getRequest().getSession(false) == null))
                .andReturn());
            try {
                assertTrue(authenticated.await(10, SECONDS));
                mockMvc.perform(withCsrf(put("/api/v1/auth/password"), csrf).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"oldPassword":"pass12345","newPassword":"newpass12345"}
                            """))
                    .andExpect(status().isOk());
            } finally {
                allowSessionCreation.countDown();
            }
            login.get(10, SECONDS);
        }
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "newpass12345"))))
            .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rollingBackAccountWriteKeepsSessionAndPassword(boolean deleteAccount) throws Exception {
        String username = randomUsername();
        var session = registerAndLogin(username, "pass12345");
        var csrf = fetchCsrfToken();
        var request = deleteAccount
            ? delete("/api/v1/account")
                .contentType("application/json")
                .content("{\"password\":\"pass12345\"}")
            : put("/api/v1/auth/password").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"oldPassword":"pass12345","newPassword":"newpass12345"}
                    """);

        new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            assertDoesNotThrow(() -> mockMvc.perform(withCsrf(request, csrf).session(session))
                .andExpect(status().isOk()));
            transaction.setRollbackOnly();
        });

        mockMvc.perform(get("/api/v1/auth/me").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.username").value(username));
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "pass12345"))))
            .andExpect(status().isOk());
    }

    @Test
    void concurrentPasswordChangesCannotBothUseTheOriginalPassword() throws Exception {
        String username = randomUsername();
        var session = registerAndLogin(username, "pass12345");
        var csrf = fetchCsrfToken();
        long userId = currentUserId(session);
        var contentionObserved = new CountDownLatch(1);
        AccountWriteLock observer = AopTestUtils.getUltimateTargetObject(accountWriteLock);
        var transaction = new TransactionTemplate(transactionManager);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var secondChange = transaction.execute(ignored -> {
                assertDoesNotThrow(() -> mockMvc.perform(withCsrf(put("/api/v1/auth/password"), csrf)
                        .session(session).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"oldPassword":"pass12345","newPassword":"firstPassword123"}
                            """))
                    .andExpect(status().isOk()));
                // 只有第二次改密所在事务观察到行锁竞争后，才提交第一次改密。
                doAnswer(call -> {
                    var conflict = assertThrows(DataAccessException.class, () ->
                        jdbc.queryForObject("SELECT id FROM t_user WHERE id = ? FOR UPDATE NOWAIT", Long.class, userId)
                    );
                    assertTrue(conflict.getMostSpecificCause() instanceof SQLException sql && sql.getErrorCode() == 3572);
                    contentionObserved.countDown();
                    return call.callRealMethod();
                }).when(observer).lockCurrentUser();
                var request = executor.submit(() -> {
                    return mockMvc.perform(withCsrf(put("/api/v1/auth/password"), csrf)
                            .session(session).contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                {"oldPassword":"pass12345","newPassword":"secondPassword123"}
                                """))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.message").value("原密码错误"))
                        .andReturn();
                });
                assertTrue(assertDoesNotThrow(() -> contentionObserved.await(5, SECONDS)));
                return request;
            });
            secondChange.get(5, SECONDS);
        } finally {
            reset(observer);
        }
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "firstPassword123"))))
            .andExpect(status().isOk());
    }

    @Test
    void loginSucceedsWhenLastLoginTimestampCannotBeWritten() throws Exception {
        jdbc.execute("""
            CREATE TRIGGER reject_last_login_for_test BEFORE UPDATE ON t_user FOR EACH ROW
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test timestamp write failure'
            """);
        try {
            String username = randomUsername();
            MockHttpSession session = registerAndLogin(username, "pass12345");
            mockMvc.perform(get("/api/v1/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));
        } finally {
            jdbc.execute("DROP TRIGGER reject_last_login_for_test");
        }
    }

    @Test
    @DisplayName("注册(201)-重复注册(409)-登录-me(字符串ID)-退出 完整流程")
    void registerLoginMeLogout() throws Exception {
        String username = randomUsername();
        String password = "pass12345";

        // 1. 注册成功 → 201 + code 0 + data.id 为字符串
        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/register"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new RegisterRequest(username, password, "测试昵称", "legacy@example.invalid"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.id").isString());

        assertEquals(1, jdbc.queryForObject(
            "SELECT COUNT(*) FROM t_user WHERE username = ? AND email IS NULL", Integer.class, username
        ));

        // 2. 重复注册 → 409 + 40901
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/register"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new RegisterRequest(username, password, null, null))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(40901));

        // 3. 登录成功（Session 生效）→ 200 + code 0
        csrf = fetchCsrfToken();
        MvcResult loginResult = mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, password))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andReturn();
        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);

        // 4. 带着登录 Session 查 me（不含密码字段）
        mockMvc.perform(get("/api/v1/auth/me").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.username").value(username))
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.data.id").isString());

        // 5. 退出登录
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/logout"), csrf).session(session))
            .andExpect(status().isOk());

        // 6. 退出后 me → 401
        mockMvc.perform(get("/api/v1/auth/me").session(session))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("密码错误登录返回 401，且不区分用户是否存在（防用户名枚举）")
    void wrongPasswordReturns401() throws Exception {
        String username = randomUsername();
        registerAndLogin(username, "pass12345");

        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "wrong-password"))))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(40101))
            .andExpect(jsonPath("$.message").value("用户名或密码错误"));

        // 用户不存在 → 同一个提示
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest("ghost_user_xxx", "whatever123"))))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.message").value("用户名或密码错误"));
    }

    @Test
    @DisplayName("连续失败登录触发防暴力冷却（PRD 12 安全要求 9）")
    void tooManyFailuresTriggersLock() throws Exception {
        String username = randomUsername();
        registerAndLogin(username, "pass12345");

        // 连续 5 次错误密码
        for (int i = 0; i < 5; i++) {
            CsrfToken csrf = fetchCsrfToken();
            mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "wrong-password"))))
                .andExpect(status().isUnauthorized());
        }

        // 第 6 次即使密码正确也被冷却拦截
        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username.toUpperCase(Locale.ROOT), "pass12345"))))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.message").value("登录尝试次数过多，请 15 分钟后再试"));
    }

    @Test
    void registrationNormalizesOptionalNicknameBeforeSaving() throws Exception {
        for (var value : List.of("  ", "  小孟  ")) {
            String username = randomUsername();
            var request = new RegisterRequest(username, "pass12345", value, null);
            mockMvc.perform(withCsrf(post("/api/v1/auth/register"), fetchCsrfToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isCreated());
            assertEquals(value.isBlank() ? null : "小孟", jdbc.queryForObject(
                "SELECT nickname FROM t_user WHERE username = ?", String.class, username
            ));
        }
    }

    @Test
    @DisplayName("修改昵称后当前用户接口返回已保存的昵称")
    void updateNicknameIsVisibleInCurrentUser() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        var csrf = fetchCsrfToken();

        mockMvc.perform(withCsrf(put("/api/v1/account/nickname"), csrf)
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nickname":"  新昵称  "}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.nickname").value("新昵称"));

        mockMvc.perform(get("/api/v1/auth/me").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.nickname").value("新昵称"));
    }

    @Test
    @DisplayName("PUT /auth/password 修改密码后旧密码失效、新密码可登录")
    void changePasswordInvalidatesOldPassword() throws Exception {
        String username = randomUsername();
        MockHttpSession session = registerAndLogin(username, "pass12345");

        // 改密码（成功即注销当前会话）
        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(put("/api/v1/auth/password"), csrf)
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(
                    new ChangePasswordRequest("pass12345", "newpass6789"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0));

        assertEquals(1L, jdbc.queryForObject(
            "SELECT session_version FROM t_user WHERE username = ?", Long.class, username
        ));
        // 旧密码登录 → 401
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "pass12345"))))
            .andExpect(status().isUnauthorized());

        // 新密码登录 → 200
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "newpass6789"))))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("DELETE /account 注销账号：业务数据与照片文件全部清理，之后无法再登录")
    void deleteAccountCleansAllUserData() throws Exception {
        String username = randomUsername();
        MockHttpSession session = registerAndLogin(username, "pass12345");
        long userId = currentUserId(session);

        // 造一点业务数据：人生阶段 + 日记 + 照片
        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"大学\",\"startDate\":\"2020-09-01\"}"))
            .andExpect(status().isCreated());
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"第一篇\",\"content\":\"正文\",\"recordDate\":\"2026-11-06\"}"))
            .andExpect(status().isCreated());
        long photoId = uploadPng(session);
        String key = jdbc.queryForObject("SELECT storage_key FROM media_file WHERE id = ?", String.class, photoId);

        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(delete("/api/v1/account"), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"incorrect\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40001));
        mockMvc.perform(get("/api/v1/auth/me").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.username").value(username));

        // 正确的当前密码才允许清理账号。
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(delete("/api/v1/account")
                .contentType("application/json")
                .content("{\"password\":\"pass12345\"}"), csrf).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0));

        // 会话已失效 → 401
        mockMvc.perform(get("/api/v1/auth/me").session(session))
            .andExpect(status().isUnauthorized());

        // 重新登录 → 401（账号已不存在）
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new LoginRequest(username, "pass12345"))))
            .andExpect(status().isUnauthorized());

        for (String table : List.of("life_stage", "diary", "media_file", "timeline_daily_summary")) {
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE user_id = ?",
                Integer.class, userId), table);
        }
        String pending = "SELECT COUNT(*) FROM pending_media_deletion WHERE storage_key = ?";
        assertEquals(1, jdbc.queryForObject(pending, Integer.class, key));
        assertTrue(Files.isRegularFile(Path.of(TEST_UPLOAD_DIR, key)));
        mediaStorage.retryPendingDeletions();
        assertEquals(0, jdbc.queryForObject(pending, Integer.class, key));
        Path userDir = Path.of(TEST_UPLOAD_DIR, String.valueOf(userId));
        if (Files.exists(userDir)) {
            try (var files = Files.walk(userDir)) {
                assertTrue(files.noneMatch(Files::isRegularFile), "注销后该用户的媒体文件应被清理");
            }
        }
    }

    @Test
    @DisplayName("非法注册参数返回 400 与 fieldErrors 明细")
    void invalidRegisterPayloadReturns400() throws Exception {
        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/auth/register"), csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(new RegisterRequest("ab", "short", null, null))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40001))
            .andExpect(jsonPath("$.data.fieldErrors").isArray());
    }

    @Test
    void passwordEncodingLimitReturns400AndKeepsExistingPassword() throws Exception {
        mockMvc.perform(get("/api/v1/auth/registration"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.enabled").value(true));

        String longPassword = "中".repeat(25);
        mockMvc.perform(jsonRequest(post("/api/v1/auth/register"), null,
                objectMapper.createObjectNode().put("username", randomUsername()).put("password", longPassword)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40001));

        String password = "中".repeat(24);
        MockHttpSession session = registerAndLogin(randomUsername(), password);
        mockMvc.perform(jsonRequest(put("/api/v1/auth/password"), session,
                objectMapper.createObjectNode().put("oldPassword", password).put("newPassword", longPassword)))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void loginRotatesSessionIdAndInvalidatesCsrfToken() throws Exception {
        String username = randomUsername();
        String password = "test-long-password";
        var session = registerAndLogin(username, password);
        String prior = session.getId();
        mockMvc.perform(withCsrf(post("/api/v1/auth/login"), fetchCsrfToken()).session(session)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(java.util.Map.of("username", username, "password", password))))
            .andExpect(status().isOk()).andExpect(cookie().maxAge("XSRF-TOKEN", 0));
        assertNotEquals(prior, session.getId());
        mockMvc.perform(post("/api/v1/auth/logout").session(session))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value(40302));
        mockMvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isOk());
    }
}
