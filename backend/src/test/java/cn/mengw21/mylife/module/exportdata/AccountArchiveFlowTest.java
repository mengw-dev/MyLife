package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountArchiveFlowTest extends BaseIntegrationTest {

    private static final String ARCHIVE = "/api/v1/exports/archive";

    @Test
    void exportsPrivateOriginalsAndRecordLinksWithoutOtherAccounts() throws Exception {
        var own = registerAndLogin(randomUsername(), "password123");
        var other = registerAndLogin(randomUsername(), "password123");
        long photoId = uploadPng(own);
        long otherPhotoId = uploadPng(other);
        long diaryId = createDiary(own, "2026-11-30", List.of(photoId));
        createDiary(other, "2026-12-01", List.of(otherPhotoId));
        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2026/11"), fetchCsrfToken()).session(own)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of(
                    "title", "十一月的回顾", "summary", "回顾正文", "coverMediaId", Long.toString(photoId)
                ))))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(put("/api/v1/month-profiles/2026/12"), fetchCsrfToken()).session(other)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"其他账号的回顾\"}"))
            .andExpect(status().isOk());

        long categoryId = createRecord(own, "/api/v1/knowledge/categories", Map.of("name", "知识分类"));
        createRecord(own, "/api/v1/knowledge/notes", Map.of(
            "categoryId", Long.toString(categoryId), "title", "归档笔记",
            "contentMarkdown", "正文", "mediaIds", List.of(Long.toString(photoId))
        ));
        long stageId = createRecord(own, "/api/v1/life-stages", Map.of("name", "测试阶段", "startDate", "2020-01-01"));
        mockMvc.perform(withCsrf(put("/api/v1/life-stages/{id}/media", stageId), fetchCsrfToken())
                .session(own).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("mediaIds", List.of(Long.toString(photoId))))))
            .andExpect(status().isOk());

        mockMvc.perform(withCsrf(post(ARCHIVE), fetchCsrfToken())).andExpect(status().isUnauthorized());
        var result = mockMvc.perform(withCsrf(post(ARCHIVE), fetchCsrfToken()).session(own))
            .andExpect(status().isOk())
            .andExpect(content().contentType("application/zip"))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andReturn();

        var entries = new HashMap<String, byte[]>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entries.put(entry.getName(), zip.readAllBytes());
            }
        }
        String photoPath = "photos/" + photoId + ".png";
        assertEquals(2, entries.size());
        assertArrayEquals(pngBytes(), entries.get(photoPath));
        assertFalse(entries.containsKey("photos/" + otherPhotoId + ".png"));
        JsonNode records = objectMapper.readTree(entries.get("records.json"));
        assertEquals(1, records.path("schemaVersion").asInt());
        assertEquals(1, records.path("diaries").size());
        assertEquals(1, records.path("monthProfiles").size());
        assertEquals("十一月的回顾", records.at("/monthProfiles/0/title").asText());
        assertEquals("回顾正文", records.at("/monthProfiles/0/summary").asText());
        assertEquals(Long.toString(photoId), records.at("/monthProfiles/0/coverMediaId").asText());
        assertEquals(Long.toString(diaryId), records.at("/diaries/0/id").asText());
        assertEquals(Long.toString(photoId), records.at("/lifeStages/0/mediaIds/0").asText());
        assertEquals(Long.toString(photoId), records.at("/knowledgeNotes/0/mediaIds/0").asText());
        assertEquals(photoPath, records.at("/photos/0/path").asText());
        assertEquals("知识分类", records.at("/knowledgeCategories/0/name").asText());
    }

    private long createRecord(MockHttpSession owner, String path, Map<String, Object> payload) throws Exception {
        String response = mockMvc.perform(withCsrf(post(path), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(payload)))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return idOf(response, "$.data.id");
    }
}
