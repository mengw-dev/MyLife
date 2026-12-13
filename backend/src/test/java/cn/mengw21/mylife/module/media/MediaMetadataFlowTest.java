package cn.mengw21.mylife.module.media;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MediaMetadataFlowTest extends BaseIntegrationTest {

    @Test
    void staleEditsDoNotOverwriteTheCurrentCaptionOrDate() throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        long id = uploadPng(owner);
        mockMvc.perform(withCsrf(put("/api/v1/media/{id}", id), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"description":"小河","takenDate":"2026-08-13","expected":{"description":null,"takenDate":null}}
                    """))
            .andExpect(status().isOk());
        mockMvc.perform(withCsrf(put("/api/v1/media/{id}", id), fetchCsrfToken()).session(owner)
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"description":"河边","takenDate":null,"expected":{"description":"小河","takenDate":null}}
                    """))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40901));
        mockMvc.perform(get("/api/v1/media/{id}", id).session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").value("小河"))
            .andExpect(jsonPath("$.data.takenDate").value("2026-08-13"));
    }

    @Test
    void albumKeywordsAreLiteralText() throws Exception {
        var owner = registerAndLogin(randomUsername(), "pass12345");
        uploadPng(owner);
        long special = uploadBytes(owner, pngBytes(), "100%_summer.png");
        for (String term : java.util.List.of("%", "_", "%_")) {
            mockMvc.perform(get("/api/v1/media").session(owner).param("q", term))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].id").value(Long.toString(special)));
        }
    }
}
