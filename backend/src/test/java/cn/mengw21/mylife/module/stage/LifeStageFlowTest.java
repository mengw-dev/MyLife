package cn.mengw21.mylife.module.stage;

import cn.mengw21.mylife.module.media.service.MediaOwnershipGuard;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 人生阶段全链路集成测试：CRUD + 排序 + 照片关联 + 跨用户隔离 + 删除解除关联
 */
class LifeStageFlowTest extends BaseIntegrationTest {

    @Test
    void staleStageSnapshotCannotOverrideMoreRecentOrder() throws Exception {
        var owner = registerAndLogin(randomUsername(), "password123");
        var original = java.util.Map.of("name", "本科", "startDate", "2023-09-01", "sortOrder", 2);
        var result = mockMvc.perform(withCsrf(post("/api/v1/life-stages"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(original)))
            .andExpect(status().isCreated()).andReturn();
        var id = idOf(result.getResponse().getContentAsString(), "$.data.id");
        var request = new java.util.HashMap<String, Object>(original);
        request.put("expected", original);
        request.put("sortOrder", 3);
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}", id), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(request)))
            .andExpect(status().isOk());
        request.put("name", "早先的表单");
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}", id), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(request)))
            .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/life-stages/{id}", id).session(owner))
            .andExpect(jsonPath("$.data.sortOrder").value(3))
            .andExpect(jsonPath("$.data.name").value("本科"));
    }

    @MockitoSpyBean
    MediaOwnershipGuard mediaOwnershipGuard;
    @Autowired PlatformTransactionManager transactionManager;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void accountDeletionWaitsForCoverWrite(boolean annualCover) throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        long userId = currentUserId(session);
        long mediaId = uploadPng(session);
        var csrf = fetchCsrfToken();
        var coverWrite = annualCover
            ? put("/api/v1/year-profiles/2025").content("""
                {"title":"年度回顾","coverMediaId":"%d"}
                """.formatted(mediaId))
            : post("/api/v1/life-stages").content("""
                {"name":"阶段","startDate":"2025-01-01","coverMediaId":"%d"}
                """.formatted(mediaId));
        var beforePhotoLock = new CountDownLatch(1);
        var finishSaving = new CountDownLatch(1);
        var deletionStarted = new CountDownLatch(1);
        MediaOwnershipGuard guardSpy = AopTestUtils.getUltimateTargetObject(mediaOwnershipGuard);
        var pauseBeforeLock = doAnswer(invocation -> {
            beforePhotoLock.countDown();
            assertTrue(finishSaving.await(10, SECONDS));
            return invocation.callRealMethod();
        });
        if (annualCover) {
            pauseBeforeLock.when(guardSpy).lockOwnedMediaFiles(userId, List.of(mediaId));
        } else {
            pauseBeforeLock.when(guardSpy).lockOwnedMediaFileIfPresent(userId, mediaId);
        }

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var save = executor.submit(() -> mockMvc.perform(withCsrf(coverWrite, csrf).session(session)
                    .contentType(MediaType.APPLICATION_JSON))
                .andExpect(annualCover ? status().isOk() : status().isCreated()).andReturn());
            try {
                assertTrue(beforePhotoLock.await(10, SECONDS));
                var deletion = executor.submit(() -> {
                    deletionStarted.countDown();
                    return mockMvc.perform(withCsrf(delete("/api/v1/account")
                            .contentType("application/json")
                            .content("{\"password\":\"pass12345\"}"), csrf).session(session))
                        .andExpect(status().isOk()).andReturn();
                });
                assertTrue(deletionStarted.await(10, SECONDS));
                assertThrows(TimeoutException.class, () -> deletion.get(250, MILLISECONDS));
                finishSaving.countDown();
                save.get(10, SECONDS);
                deletion.get(10, SECONDS);
            } finally {
                finishSaving.countDown();
            }
        }
        mockMvc.perform(get("/api/v1/auth/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void diaryWriteWaitsForStageDeletionBeforeCheckingAssociation() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        var csrf = fetchCsrfToken();
        var created = mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"阶段","startDate":"2025-01-01"}
                    """))
            .andExpect(status().isCreated()).andReturn();
        long stageId = idOf(created.getResponse().getContentAsString(), "$.data.id");
        var transaction = new TransactionTemplate(transactionManager);
        var diaryStarted = new CountDownLatch(1);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var diary = transaction.execute(ignored -> {
                assertDoesNotThrow(() -> mockMvc.perform(withCsrf(delete("/api/v1/life-stages/{id}", stageId), csrf)
                        .session(session))
                    .andExpect(status().isOk()));
                var request = executor.submit(() -> {
                    diaryStarted.countDown();
                    return mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf).session(session)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                {"title":"日记","content":"正文","recordDate":"2025-01-03","stageId":"%d"}
                                """.formatted(stageId)))
                        .andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.message").value("阶段不存在"))
                        .andReturn();
                });
                assertTrue(assertDoesNotThrow(() -> diaryStarted.await(5, SECONDS)));
                assertThrows(TimeoutException.class, () -> request.get(250, MILLISECONDS));
                return request;
            });
            diary.get(5, SECONDS);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void savingCoverHoldsPhotoLockUntilStageIsSaved(boolean update) throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        long userId = currentUserId(session);
        long mediaId = uploadPng(session);
        var csrf = fetchCsrfToken();
        Long stageId = null;
        if (update) {
            String response = mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf).session(session)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"name":"旧阶段","startDate":"2020-01-01"}
                        """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            stageId = idOf(response, "$.data.id");
        }

        var coverLocked = new CountDownLatch(1);
        var deleteStarted = new CountDownLatch(1);
        var finishSaving = new CountDownLatch(1);
        MediaOwnershipGuard guardSpy = AopTestUtils.getUltimateTargetObject(mediaOwnershipGuard);
        doAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            var photo = invocation.callRealMethod();
            coverLocked.countDown();
            assertTrue(finishSaving.await(10, SECONDS));
            return photo;
        }).when(guardSpy).lockOwnedMediaFileIfPresent(userId, mediaId);

        var saveRequest = withCsrf(update ? put("/api/v1/life-stages/{id}", stageId) : post("/api/v1/life-stages"), csrf)
            .session(session).contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"name":"有封面的阶段","startDate":"2020-01-01","coverMediaId":"%d"}
                """.formatted(mediaId));
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var save = executor.submit(() -> mockMvc.perform(saveRequest)
                .andExpect(update ? status().isOk() : status().isCreated()).andReturn());
            try {
                assertTrue(coverLocked.await(10, SECONDS), "阶段保存未取得照片锁");
                var photoDelete = executor.submit(() -> {
                    deleteStarted.countDown();
                    return mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", mediaId), csrf).session(session))
                        .andExpect(status().isConflict()).andReturn();
                });
                assertTrue(deleteStarted.await(10, SECONDS));
                assertThrows(TimeoutException.class, () -> photoDelete.get(250, MILLISECONDS));
                finishSaving.countDown();
                var response = save.get(10, SECONDS).getResponse();
                photoDelete.get(10, SECONDS);
                long savedStageId = update ? stageId : idOf(response.getContentAsString(), "$.data.id");
                mockMvc.perform(get("/api/v1/life-stages/{id}", savedStageId).session(session))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.coverMediaId").value(Long.toString(mediaId)));
            } finally {
                finishSaving.countDown();
            }
        }
    }

    @Test
    void longStageDescriptionReturnsBadRequest() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        var csrf = fetchCsrfToken();
        var request = objectMapper.createObjectNode()
            .put("name", "大学生活")
            .put("startDate", "2020-01-01")
            .put("description", "记".repeat(10001));

        mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(request)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.fieldErrors[0].field").value("description"));
        mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(request.put("description", "记".repeat(10000)))))
            .andExpect(status().isCreated());
    }

    @Test
    void duplicateStageInOrderRequestDoesNotChangeStoredOrder() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        var csrf = fetchCsrfToken();
        var created = mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"阶段","startDate":"2020-01-01","sortOrder":5}
                    """))
            .andExpect(status().isCreated()).andReturn();
        long id = idOf(created.getResponse().getContentAsString(), "$.data.id");

        mockMvc.perform(withCsrf(put("/api/v1/life-stages/order"), csrf).session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"items":[{"id":"%d","sortOrder":1},{"id":"%d","sortOrder":9}]}
                    """.formatted(id, id)))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/life-stages/{id}", id).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.sortOrder").value(5));
    }

    @Test
    @DisplayName("阶段完整 CRUD（创建返回字符串 ID，详情/修改/删除）")
    void crud() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");

        // 创建
        CsrfToken csrf = fetchCsrfToken();
        MvcResult createResult = mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"大学生活\",\"startDate\":\"2023-09-01\",\"endDate\":\"2027-06-30\",\"description\":\"我的大学阶段\",\"sortOrder\":1}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.id").isString())
            .andReturn();
        long id = idOf(createResult.getResponse().getContentAsString(), "$.data.id");

        // 列表含该阶段
        mockMvc.perform(get("/api/v1/life-stages").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].name").value("大学生活"));

        // 详情
        mockMvc.perform(get("/api/v1/life-stages/{id}", id).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").value("我的大学阶段"));

        // 修改
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}", id), csrf)
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"大学生活2\",\"startDate\":\"2023-09-01\",\"endDate\":\"2027-06-30\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/life-stages/{id}", id).session(session))
            .andExpect(jsonPath("$.data.name").value("大学生活2"));

        // 删除
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(delete("/api/v1/life-stages/{id}", id), csrf).session(session))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/life-stages/{id}", id).session(session))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("开始日期晚于结束日期 → 400")
    void invalidDateRange() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"错误阶段\",\"startDate\":\"2027-06-30\",\"endDate\":\"2023-09-01\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("开始日期不能晚于结束日期"));
    }

    @Test
    @DisplayName("跨用户访问他人阶段 → 404（不暴露资源存在性）")
    void crossUserAccessReturns404() throws Exception {
        MockHttpSession owner = registerAndLogin(randomUsername(), "pass12345");
        MockHttpSession stranger = registerAndLogin(randomUsername(), "pass12345");

        CsrfToken csrf = fetchCsrfToken();
        String json = mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                .session(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"私人阶段\",\"startDate\":\"2020-01-01\"}"))
            .andReturn().getResponse().getContentAsString();
        long id = idOf(json, "$.data.id");

        mockMvc.perform(get("/api/v1/life-stages/{id}", id).session(stranger))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value(40401));

        CsrfToken csrf2 = fetchCsrfToken();
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}", id), csrf2)
                .session(stranger)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"篡改\",\"startDate\":\"2020-01-01\"}"))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("批量调整顺序 + 照片关联完整替换")
    void orderAndMedia() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        long mediaId = uploadPng(session);
        CsrfToken csrf = fetchCsrfToken();

        long a = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(java.util.Map.of(
                        "name", "A", "startDate", "2020-01-01", "endDate", "2021-01-01",
                        "description", "阶段描述", "coverMediaId", Long.toString(mediaId), "sortOrder", 1))))
                .andReturn().getResponse().getContentAsString(), "$.data.id");
        long b = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"B\",\"startDate\":\"2020-01-01\",\"sortOrder\":2}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        // 封面和阶段照片列表分别保存。
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}/media", a), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + mediaId + "]}"))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/life-stages/{id}", a).session(session))
            .andExpect(jsonPath("$.data.mediaIds[0]").value(String.valueOf(mediaId)));

        for (String invalid : java.util.List.of("{}", "{\"mediaIds\":null}")) {
            mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}/media", a), fetchCsrfToken())
                    .session(session).contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest());
        }

        // 批量调整顺序：A→3、B→1
        csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/order"), csrf)
                .session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[{\"id\":" + a + ",\"sortOrder\":3},{\"id\":" + b + ",\"sortOrder\":1}]}"))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/life-stages").session(session))
            .andExpect(jsonPath("$.data[0].name").value("B"))
            .andExpect(jsonPath("$.data[1].name").value("A"));
        mockMvc.perform(get("/api/v1/life-stages/{id}", a).session(session))
            .andExpect(jsonPath("$.data.sortOrder").value(3))
            .andExpect(jsonPath("$.data.endDate").value("2021-01-01"))
            .andExpect(jsonPath("$.data.description").value("阶段描述"))
            .andExpect(jsonPath("$.data.coverMediaId").value(Long.toString(mediaId)))
            .andExpect(jsonPath("$.data.mediaIds[0]").value(Long.toString(mediaId)));
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}/media", a), fetchCsrfToken())
                .session(session).contentType(MediaType.APPLICATION_JSON).content("{\"mediaIds\":[]}"))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/life-stages/{id}", a).session(session))
            .andExpect(jsonPath("$.data.mediaIds").isEmpty())
            .andExpect(jsonPath("$.data.coverMediaId").value(Long.toString(mediaId)));
    }

    @Test
    @DisplayName("删除阶段后日记保留且 stageId 置空")
    void deleteStageKeepsDiaryWithNullStage() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();

        long stageId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/life-stages"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"大学\",\"startDate\":\"2020-01-01\"}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");
        long diaryId = idOf(
            mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf)
                    .session(session).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"日记\",\"content\":\"正文\",\"recordDate\":\"2021-05-01\",\"stageId\":" + stageId + "}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        mockMvc.perform(withCsrf(delete("/api/v1/life-stages/{id}", stageId), csrf).session(session))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/diaries/{id}", diaryId).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.stageId").doesNotExist());
    }
}
