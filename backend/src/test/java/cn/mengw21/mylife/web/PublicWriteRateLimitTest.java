package cn.mengw21.mylife.web;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "mylife.public-write-limit-enabled=true")
class PublicWriteRateLimitTest extends BaseIntegrationTest {

    @Test
    void rateLimitsPublicWritesByAddressAndEndpoint() throws Exception {
        int rejected = 0;
        for (int attempt = 0; attempt < 20; attempt++) {
            var response = mockMvc.perform(withCsrf(post("/api/v1/auth/register"), fetchCsrfToken())
                    .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse();
            if (response.getStatus() == 429) {
                assertTrue(Integer.parseInt(response.getHeader("Retry-After")) > 0);
                rejected++;
            }
        }
        assertTrue(rejected > 0);
        mockMvc.perform(withCsrf(post("/api/v1/auth/register"), fetchCsrfToken())
                .with(request -> {
                    request.setRemoteAddr("192.0.2.10");
                    return request;
                }).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(withCsrf(post("/api/v1/auth/password/reset"), fetchCsrfToken())
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
    }
}
