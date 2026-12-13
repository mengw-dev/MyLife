package cn.mengw21.mylife.web;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 基础框架集成测试
 * <p>
 * 验证基础设施：认证拦截、CSRF、统一异常、参数校验（对齐《02-API接口文档》1.5/1.6）。
 */
class WebInfrastructureFlowTest extends BaseIntegrationTest {

    @Test
    void openApiDistinguishesAnonymousOperationsFromSessionEndpoints() throws Exception {
        var spec = mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        var document = objectMapper.readTree(spec);
        assertThat(document.path("security").get(0).has("session")).isTrue();
        var paths = document.path("paths");
        for (String endpoint : List.of(
            "get auth/csrf", "get auth/registration", "get trial/templates",
            "post auth/register", "post auth/login", "post auth/password/reset", "post trial/session"
        )) {
            String[] operation = endpoint.split(" ");
            var security = paths.path("/api/v1/" + operation[1]).path(operation[0]).path("security");
            assertThat(security.isArray() && security.isEmpty())
                .as(endpoint).isTrue();
        }
        var currentUser = paths.path("/api/v1/auth/me").path("get");
        assertThat(currentUser.isObject()).isTrue();
        assertThat(currentUser.has("security")).isFalse();
    }

    @Test
    @DisplayName("Spring 上下文加载成功")
    void contextLoads() {
    }

    @Test
    @DisplayName("未登录访问受保护接口返回 401 JSON（code=40101）")
    void unauthenticatedRequestReturns401Json() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(40101))
            .andExpect(jsonPath("$.message").value("未登录或登录已过期"));
    }

    @Test
    @DisplayName("CSRF 端点允许匿名访问并下发 XSRF-TOKEN Cookie（code=0）")
    void csrfEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/api/v1/auth/csrf"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(0))
            .andExpect(jsonPath("$.data.token").isNotEmpty())
            .andExpect(cookie().exists("XSRF-TOKEN"));
    }

    @Test
    @DisplayName("业务异常转换成 HTTP 400（code=40001）")
    void businessExceptionReturns400() throws Exception {
        mockMvc.perform(get("/api/v1/test/business-error").with(user("tester")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40001))
            .andExpect(jsonPath("$.message").value("用户名已存在"));
    }

    @Test
    @DisplayName("参数校验失败转换成 HTTP 400 并返回 fieldErrors 明细")
    void validationFailureReturns400() throws Exception {
        mockMvc.perform(withCsrf(post("/api/v1/test/validate"), fetchCsrfToken())
                .with(user("tester"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(40001))
            .andExpect(jsonPath("$.message").value("参数校验失败"))
            .andExpect(jsonPath("$.data.fieldErrors[0].field").value("title"))
            .andExpect(jsonPath("$.data.fieldErrors[0].message").value("标题不能为空"));
    }

    @Test
    void requestMappingPreservesClientErrorsAndPersistsMediaDescription() throws Exception {
        MockHttpSession session = registerAndLogin(randomUsername(), "pass12345");
        mockMvc.perform(withCsrf(multipart("/api/v1/media"), fetchCsrfToken()).session(session))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.data.fieldErrors[0].field").value("file"));
        mockMvc.perform(withCsrf(post("/api/v1/diaries"), fetchCsrfToken())
                .session(session).contentType(MediaType.TEXT_PLAIN).content("text"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.code").value(41501));
        mockMvc.perform(jsonRequest(put("/api/v1/life-stages/order"), session,
                objectMapper.readTree("{\"items\":[null]}")))
            .andExpect(status().isBadRequest());

        var file = new MockMultipartFile("file", "photo.png", "image/png", pngBytes());
        var upload = withCsrf(multipart("/api/v1/media").file(file), fetchCsrfToken())
            .session(session).param("description", "  散步照片  ");
        long id = idOf(mockMvc.perform(upload).andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.description").value("散步照片"))
            .andReturn().getResponse().getContentAsString(), "$.data.id");
        mockMvc.perform(get("/api/v1/media/{id}", id).session(session))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.description").value("散步照片"));
    }
}
