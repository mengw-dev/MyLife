package cn.mengw21.mylife.module.media;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 照片纳入搜索的真实库链路：媒体 union 分支、关键词匹配文件名/描述、阶段筛选排除照片。
 */
class MediaSearchFlowTest extends BaseIntegrationTest {

    @Test
    void recordPageOnlyUsesTheFirstLinkedPhotoOfTheCurrentUser() throws Exception {
        MockHttpSession owner = registerAndLogin(randomUsername(), "password-1234");
        MockHttpSession other = registerAndLogin(randomUsername(), "password-1234");
        long first = uploadBytes(owner, pngBytes(), "第一张.png");
        long second = uploadBytes(owner, pngBytes(), "第二张.png");
        createDiary(owner, "2026-06-24", List.of(first, second));
        createDiary(other, "2026-06-24", List.of());

        mockMvc.perform(get("/api/v1/search").session(owner).param("q", "日记正文"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.records[0].coverMediaId").value(String.valueOf(first)));
        mockMvc.perform(get("/api/v1/timeline/records").session(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.records[0].coverMediaId").value(String.valueOf(first)));
        mockMvc.perform(get("/api/v1/search").session(other).param("q", "日记正文"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].coverMediaId").doesNotExist());
    }

    @Test
    void mediaMatchesKeywordInFilenameAndDescriptionAndJoinsAllTypes() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "password-1234");
        long mediaId = uploadBytes(session, pngBytes(), "宿舍门口.png");

        mockMvc.perform(get("/api/v1/search").session(session)
                .param("q", "宿舍").param("types", "media"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].type").value("media"))
            .andExpect(jsonPath("$.data.records[0].title").value("宿舍门口.png"));

        mockMvc.perform(get("/api/v1/search").session(session).param("q", "宿舍"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.records[?(@.type == 'media')]").exists());

        mockMvc.perform(withCsrf(put("/api/v1/media/" + mediaId), fetchCsrfToken()).session(session)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("description", "傍晚的东门灯光"))))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/search").session(session)
                .param("q", "东门").param("types", "media"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(get("/api/v1/search").session(session)
                .param("q", "宿舍").param("stageId", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(0));
    }
}
