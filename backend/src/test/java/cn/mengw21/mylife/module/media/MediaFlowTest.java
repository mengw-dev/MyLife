package cn.mengw21.mylife.module.media;

import cn.mengw21.mylife.module.media.service.MediaStorageService;
import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 照片全链路集成测试：上传校验 / 鉴权读取 / 引用保护删除 / 跨用户隔离
 */
class MediaFlowTest extends BaseIntegrationTest {

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired MediaStorageService storage;
    @Autowired JdbcTemplate jdbc;

    @Test
    void deletingSelectedPhotoAdvancesReviewVersionOnlyOnCommit() throws Exception {
        var owner = registerAndLogin(randomUsername(), "password123");
        long photo = uploadPng(owner);
        String reviewPath = "/api/v1/year-profiles/2026";
        String request = """
            {"title":"精选照片","expectedVersion":0,"highlights":[{"type":"photo","id":"%d"}]}
            """.formatted(photo);
        mockMvc.perform(withCsrf(put(reviewPath), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(request))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        var csrf = fetchCsrfToken();
        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            assertDoesNotThrow(() ->
                mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", photo), csrf).session(owner))
                    .andExpect(status().isOk()));
            transaction.setRollbackOnly();
        });
        mockMvc.perform(get(reviewPath).session(owner))
            .andExpect(jsonPath("$.data.version").value(1))
            .andExpect(jsonPath("$.data.highlights.length()").value(1));
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", photo), csrf).session(owner))
            .andExpect(status().isOk());
        mockMvc.perform(get(reviewPath).session(owner))
            .andExpect(jsonPath("$.data.version").value(2))
            .andExpect(jsonPath("$.data.highlights.length()").value(0));
        assertEquals(0, jdbc.queryForObject("""
            SELECT COUNT(*) FROM year_profile_highlight WHERE record_type = 'photo' AND record_id = ?
            """, Integer.class, photo));
    }

    @Test
    void photoDateUpdatesPreserveLegacyRequestsAndThumbnailsUseTheSameAccessRules() throws Exception {
        var owner = registerAndLogin(randomUsername(), "a-long-test-password");
        var other = registerAndLogin(randomUsername(), "a-long-test-password");
        var original = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB), "png", original);
        var file = new MockMultipartFile("file", "wide.png", "image/png", original.toByteArray());
        var uploaded = mockMvc.perform(withCsrf(multipart("/api/v1/media").file(file), fetchCsrfToken())
                .param("takenDate", "2024-02-29").session(owner))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.takenDate").value("2024-02-29"))
            .andReturn();
        long id = idOf(uploaded.getResponse().getContentAsString(), "$.data.id");
        mockMvc.perform(withCsrf(put("/api/v1/media/{id}", id), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"description":"保留日期"}
                    """))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.takenDate").value("2024-02-29"));
        var thumbnail = mockMvc.perform(get("/api/v1/media/{id}/thumbnail", id).session(owner))
            .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andReturn();
        var small = ImageIO.read(new ByteArrayInputStream(thumbnail.getResponse().getContentAsByteArray()));
        assertEquals(320, small.getWidth());
        assertEquals(160, small.getHeight());
        mockMvc.perform(get("/api/v1/media/{id}/thumbnail", id).session(other))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/media/{id}/thumbnail", id))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/media/{id}/thumbnail", id).param("size", "original").session(owner))
            .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/media/{id}/content", id).session(owner))
            .andExpect(status().isOk()).andExpect(content().bytes(original.toByteArray()));
        mockMvc.perform(withCsrf(put("/api/v1/media/{id}", id), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"description":"日期未知","takenDate":null}
                    """))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.takenDate").isEmpty());
        mockMvc.perform(get("/api/v1/media/{id}", id).session(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.takenDate").isEmpty());
    }

    @Test
    void accountDeletionRetainsFailedFileCleanupForRetry() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        long mediaId = uploadPng(session);
        String key = jdbc.queryForObject("SELECT storage_key FROM media_file WHERE id = ?", String.class, mediaId);
        var path = Path.of(TEST_UPLOAD_DIR).resolve(key);
        Files.delete(path);
        Files.createDirectory(path);
        var obstruction = Files.writeString(path.resolve("obstruction.txt"), "temporary test file");

        mockMvc.perform(withCsrf(delete("/api/v1/account")
                .contentType("application/json")
                .content("{\"password\":\"pass12345\"}"), fetchCsrfToken()).session(session))
            .andExpect(status().isOk());
        assertTrue(Files.exists(obstruction));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM pending_media_deletion WHERE storage_key = ?", Integer.class, key));
        storage.retryPendingDeletions();
        assertEquals(1, jdbc.queryForObject("""
            SELECT COUNT(*) FROM pending_media_deletion
            WHERE storage_key = ? AND next_attempt_at > UTC_TIMESTAMP(3)
            """, Integer.class, key));

        Files.delete(obstruction);
        jdbc.update("UPDATE pending_media_deletion SET next_attempt_at = UTC_TIMESTAMP(3) WHERE storage_key = ?", key);
        storage.retryPendingDeletions();
        assertFalse(Files.exists(path));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM pending_media_deletion WHERE storage_key = ?", Integer.class, key));
    }
    @Test
    void photoNameMustFitTheOriginalNameColumn() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        byte[] png = pngBytes();
        String longestValidName = "照".repeat(251) + ".png";
        var tooLong = new MockMultipartFile("file", "图" + longestValidName, "image/png", png);
        var valid = new MockMultipartFile("file", longestValidName, "image/png", png);
        var csrf = fetchCsrfToken();

        mockMvc.perform(withCsrf(multipart("/api/v1/media").file(tooLong), csrf).session(session))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("照片文件名最长 255 字符"));
        mockMvc.perform(get("/api/v1/media").session(session))
            .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(withCsrf(multipart("/api/v1/media").file(valid), csrf).session(session))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.originalName").value(longestValidName));
    }
    @Test
    @DisplayName("上传事务回滚时移除已经写入的照片文件")
    void uploadRollbackRemovesStoredFile() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        Path storedFile = new TransactionTemplate(transactions).execute(transaction -> {
            long mediaId = assertDoesNotThrow(() -> uploadPng(session));
            Path path = findStoredMediaPath(mediaId);
            assertTrue(Files.isRegularFile(path));
            transaction.setRollbackOnly();
            return path;
        });

        assertFalse(Files.exists(storedFile));
        mockMvc.perform(get("/api/v1/media").session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    @DisplayName("删除事务回滚时保留照片记录和文件，提交删除后清理文件")
    void deleteOnlyRemovesFileAfterCommit() throws Exception {
        var session = registerAndLogin(randomUsername(), "pass12345");
        long mediaId = uploadPng(session);
        Path storedFile = findStoredMediaPath(mediaId);
        CsrfToken csrf = fetchCsrfToken();

        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            assertDoesNotThrow(() ->
                mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", mediaId), csrf).session(session))
                    .andExpect(status().isOk()));
            assertTrue(Files.isRegularFile(storedFile));
            transaction.setRollbackOnly();
        });

        mockMvc.perform(get("/api/v1/media/{id}", mediaId).session(session))
            .andExpect(status().isOk());
        assertTrue(Files.isRegularFile(storedFile));

        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", mediaId), csrf).session(session))
            .andExpect(status().isOk());
        assertFalse(Files.exists(storedFile));
    }

    private Path findStoredMediaPath(long mediaId) {
        String storageKey = jdbc.queryForObject(
            "SELECT storage_key FROM media_file WHERE id = ?",
            String.class,
            mediaId
        );
        return Path.of(TEST_UPLOAD_DIR).resolve(storageKey);
    }

    @Test
    @DisplayName("上传 PNG 成功：返回字符串 ID、MIME、大小，原图可鉴权读取")
    void uploadAndRead() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        byte[] png = pngBytes();

        CsrfToken csrf = fetchCsrfToken();
        MockMultipartFile file = new MockMultipartFile("file", "photo.png", "image/png", png);
        MockMultipartHttpServletRequestBuilder builder = multipart("/api/v1/media");
        builder.file(file);
        String json = mockMvc.perform(withCsrf(builder, csrf)
                .session(session))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.id").isString())
            .andExpect(jsonPath("$.data.mimeType").value("image/png"))
            .andReturn().getResponse().getContentAsString();
        long id = idOf(json, "$.data.id");

        // 列表含 1 条
        mockMvc.perform(get("/api/v1/media").session(session))
            .andExpect(jsonPath("$.data.total").value(1));

        // 详情
        mockMvc.perform(get("/api/v1/media/{id}", id).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.originalName").value("photo.png"));

        // 原图：登录后可读取，返回真实字节
        mockMvc.perform(get("/api/v1/media/{id}/content", id).session(session))
            .andExpect(status().isOk())
            .andExpect(content().contentType("image/png"))
            .andExpect(content().bytes(png));

        // 未登录读取原图 → 401
        mockMvc.perform(get("/api/v1/media/{id}/content", id))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("伪造文件（扩展名与真实内容不符）→ 415 拒绝")
    void rejectFakeFile() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();

        // .jpg 扩展名，内容其实是文本
        MockMultipartFile fake = new MockMultipartFile("file", "fake.jpg", "image/jpeg",
            "not an image at all".getBytes());
        MockMultipartHttpServletRequestBuilder fakeBuilder = multipart("/api/v1/media");
        fakeBuilder.file(fake);
        mockMvc.perform(withCsrf(fakeBuilder, csrf)
                .session(session))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.code").value(41501));

        // 不被支持的扩展名
        MockMultipartFile bmp = new MockMultipartFile("file", "a.bmp", "image/bmp", pngBytes());
        MockMultipartHttpServletRequestBuilder bmpBuilder = multipart("/api/v1/media");
        bmpBuilder.file(bmp);
        mockMvc.perform(withCsrf(bmpBuilder, csrf)
                .session(session))
            .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    @DisplayName("被日记引用的照片删除 → 409；解除引用后可删除")
    void referencedMediaCannotBeDeleted() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        CsrfToken csrf = fetchCsrfToken();
        long mediaId = uploadPng(session);

        // 建日记引用它
        long diaryId = idOf(
            mockMvc.perform(withCsrf(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/diaries"), csrf)
                    .session(session).contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"日记\",\"content\":\"正文\",\"recordDate\":\"2026-11-06\",\"mediaIds\":[" + mediaId + "]}"))
                .andReturn().getResponse().getContentAsString(), "$.data.id");

        // 删除照片 → 409
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", mediaId), csrf).session(session))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.message").value("照片仍被引用，无法删除"));

        // 解除引用（删除日记）后再删 → 成功
        mockMvc.perform(withCsrf(delete("/api/v1/diaries/{id}", diaryId), csrf).session(session))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", mediaId), csrf).session(session))
            .andExpect(status().isOk());

        // 删除后详情 → 404
        mockMvc.perform(get("/api/v1/media/{id}", mediaId).session(session))
            .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("跨用户访问他人照片（详情/原图/删除）→ 404")
    void crossUserIsolation() throws Exception {
        MockHttpSession owner = registerAndLogin(randomUsername(), "pass12345");
        MockHttpSession stranger = registerAndLogin(randomUsername(), "pass12345");
        long mediaId = uploadPng(owner);

        mockMvc.perform(get("/api/v1/media/{id}", mediaId).session(stranger))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/media/{id}/content", mediaId).session(stranger))
            .andExpect(status().isNotFound());

        CsrfToken csrf = fetchCsrfToken();
        mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", mediaId), csrf).session(stranger))
            .andExpect(status().isNotFound());
    }

    @Test
    void rolledBackUploadDoesNotLeaveItsFileBehind() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        Path folder = Path.of(TEST_UPLOAD_DIR, Long.toString(currentUserId(session)));
        long mediaId = new TransactionTemplate(transactions).execute(status -> {
            try {
                long id = uploadPng(session);
                try (var files = Files.list(folder)) {
                    assertEquals(1, files.count());
                }
                status.setRollbackOnly();
                return id;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        try (var files = Files.list(folder)) {
            assertEquals(0, files.count());
        }
        mockMvc.perform(get("/api/v1/media/{id}", mediaId).session(session)).andExpect(status().isNotFound());
    }

    @Test
    void photoReferenceAndDeleteCannotBothSucceed() throws Exception {
        var session = registerAndLogin(randomUsername(), "a-long-test-password");
        long photo = uploadPng(session);
        var csrf = fetchCsrfToken();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var attach = executor.submit(() -> {
                start.await();
                return mockMvc.perform(withCsrf(post("/api/v1/diaries"), csrf).session(session)
                    .contentType(MediaType.APPLICATION_JSON).content(diaryJson("2024-12-31", List.of(photo))))
                    .andReturn().getResponse().getStatus();
            });
            var remove = executor.submit(() -> {
                start.await();
                return mockMvc.perform(withCsrf(delete("/api/v1/media/{id}", photo), csrf).session(session))
                    .andReturn().getResponse().getStatus();
            });
            start.countDown();
            int created = attach.get(15, java.util.concurrent.TimeUnit.SECONDS);
            int deleted = remove.get(15, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue((created == 201 && deleted == 409) || (created == 404 && deleted == 200),
                "attach=" + created + ", delete=" + deleted);
        }
    }
}
