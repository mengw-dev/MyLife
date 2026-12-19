package cn.mengw21.mylife.module.yearbook;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class YearbookFlowTest extends BaseIntegrationTest {
    private static final String BOOK = "/api/v1/yearbook/";
    private static final String PASSWORD = "Example#45890";

    @Test
    void coverAndMemoriesUseActualRecordDates() throws Exception {
        var owner = registerAndLogin(randomUsername(), PASSWORD);
        var today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var past = today.minusYears(4).toString();
        mockMvc.perform(get(BOOK + "cover").session(owner))
            .andExpect(jsonPath("$.data.firstYear").isEmpty());
        for (int version : List.of(0, 1)) {
            mockMvc.perform(withCsrf(put(BOOK + "cover"), fetchCsrfToken()).session(owner)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"title":"旧时光","dedication":"留给自己","expectedVersion":0}
                        """))
                .andExpect(version == 0 ? status().isOk() : status().isConflict());
        }
        createDiary(owner, past, List.of());
        createDiary(owner, today.toString(), List.of());
        mockMvc.perform(get(BOOK + "cover").session(owner))
            .andExpect(jsonPath("$.data.cover.title").value("旧时光"))
            .andExpect(jsonPath("$.data.firstYear").value(today.getYear() - 4))
            .andExpect(jsonPath("$.data.lastYear").value(today.getYear()));
        mockMvc.perform(get(BOOK + "memories").session(owner))
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0]").value(past));
        createDiary(owner, today.minusDays(1).toString(), List.of());
        mockMvc.perform(get(BOOK + "memories?random=true&previous=" + past).session(owner))
            .andExpect(jsonPath("$.data[0]").value(today.minusDays(1).toString()));
    }

    @Test
    void dedicationTitleIsPrivateAndSurvivesUpdatesFromOlderClients() throws Exception {
        var owner = registerAndLogin(randomUsername(), PASSWORD);
        var other = registerAndLogin(randomUsername(), PASSWORD);
        mockMvc.perform(withCsrf(put(BOOK + "cover"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"旧时光","dedicationTitle":" 给明天 ","dedication":"第一行\\n第二行","expectedVersion":0}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.dedicationTitle").value("给明天"))
            .andExpect(jsonPath("$.data.dedication").value("第一行\n第二行"));
        mockMvc.perform(get(BOOK + "cover").session(other))
            .andExpect(jsonPath("$.data.cover.dedicationTitle").value(""));
        mockMvc.perform(withCsrf(put(BOOK + "cover"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"旧时光","dedication":"新寄语","expectedVersion":1}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.dedicationTitle").value("给明天"));
        mockMvc.perform(withCsrf(put(BOOK + "cover"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"旧时光","dedicationTitle":"%s","dedication":"","expectedVersion":2}
                    """.formatted("字".repeat(49))))
            .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(put(BOOK + "cover"), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"旧时光","dedicationTitle":"","dedication":"","expectedVersion":2}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.dedicationTitle").value(""));
    }

    @Test
    void afterthoughtsKeepSubmissionOrderBeyondNineEntries() throws Exception {
        var owner = registerAndLogin(randomUsername(), PASSWORD);
        long diary = createDiary(owner, "2021-05-06", List.of());
        String notes = BOOK + "diaries/" + diary + "/afterthoughts";
        for (int i = 0; i < 12; i++) {
            mockMvc.perform(withCsrf(put(notes + "/" + UUID.randomUUID()), fetchCsrfToken()).session(owner)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"补记" + i + "\"}"))
                .andExpect(status().isOk());
        }
        var result = mockMvc.perform(get(notes).session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(12));
        for (int i = 0; i < 12; i++) {
            result.andExpect(jsonPath("$.data[" + i + "].content").value("补记" + i));
        }
    }

    @Test
    void removingAnAfterthoughtRejectsDelayedSubmissionOfTheSameKey() throws Exception {
        var owner = registerAndLogin(randomUsername(), PASSWORD);
        long diary = createDiary(owner, "2021-05-06", List.of());
        String notes = BOOK + "diaries/" + diary + "/afterthoughts";
        String submission = notes + "/" + UUID.randomUUID();
        String text = "{\"content\":\"不再保留的补记\"}";
        var saved = mockMvc.perform(withCsrf(put(submission), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(text))
            .andExpect(status().isOk()).andReturn();
        long id = idOf(saved.getResponse().getContentAsString(), "$.data[0].id");
        mockMvc.perform(withCsrf(delete(notes + "/" + id), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(put(submission), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(text))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(40901));
        mockMvc.perform(get(notes).session(owner)).andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(withCsrf(put(notes + "/" + UUID.randomUUID()), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content(text))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void bookmarksAndAfterthoughtsFollowOnlyTheirOwnDiaryThroughTrash() throws Exception {
        var owner = registerAndLogin(randomUsername(), PASSWORD);
        var other = registerAndLogin(randomUsername(), PASSWORD);
        long mediaId = uploadPng(owner);
        long id = createDiary(owner, "2021-05-06", List.of(mediaId));
        String photo = BOOK + "photos/" + mediaId + "/entries";
        mockMvc.perform(get(photo).session(owner))
            .andExpect(jsonPath("$.data[0].id").value(Long.toString(id)));
        mockMvc.perform(get(photo).session(other)).andExpect(status().isNotFound());
        String fold = BOOK + "bookmarks/diary/" + id + "?folded=true";
        String notes = BOOK + "diaries/" + id + "/afterthoughts";
        String key = notes + "/" + UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(withCsrf(put(fold), fetchCsrfToken()).session(owner)).andExpect(status().isOk());
            mockMvc.perform(withCsrf(put(key), fetchCsrfToken()).session(owner)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"又见面了\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        }
        mockMvc.perform(withCsrf(put(fold), fetchCsrfToken()).session(other)).andExpect(status().isNotFound());
        mockMvc.perform(get(notes).session(other)).andExpect(status().isNotFound());
        mockMvc.perform(get(BOOK + "bookmarks").session(other)).andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(withCsrf(delete("/api/v1/diaries/" + id), fetchCsrfToken()).session(owner))
            .andExpect(status().isOk());
        mockMvc.perform(get(BOOK + "bookmarks").session(owner)).andExpect(jsonPath("$.data").isEmpty());
        mockMvc.perform(get(notes).session(owner)).andExpect(status().isNotFound());
        String trash = mockMvc.perform(get("/api/v1/deleted-records").session(owner))
            .andReturn().getResponse().getContentAsString();
        long archive = idOf(trash, "$.data.records[0].id");
        mockMvc.perform(withCsrf(post("/api/v1/deleted-records/" + archive + "/restore"), fetchCsrfToken())
                .session(owner)).andExpect(status().isOk());
        mockMvc.perform(get(BOOK + "bookmarks").session(owner))
            .andExpect(jsonPath("$.data[0].date").value("2021-05-06"));
        mockMvc.perform(get(notes).session(owner)).andExpect(jsonPath("$.data[0].content").value("又见面了"));
    }
}
