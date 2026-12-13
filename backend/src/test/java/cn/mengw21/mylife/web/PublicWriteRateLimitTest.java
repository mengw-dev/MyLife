package cn.mengw21.mylife.web;

import cn.mengw21.mylife.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "mylife.public-write-limit-enabled=true")
@Import(PublicWriteRateLimitTest.TestTime.class)
class PublicWriteRateLimitTest extends BaseIntegrationTest {

    @TestConfiguration
    static class TestTime {
        @Bean
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-01-01T10:00:15Z"), ZoneOffset.UTC);
        }
    }

    @Test
    void rateLimitsPublicWritesByAddressAndEndpoint() throws Exception {
        // MockMvc 只调用本地校验逻辑；固定窗口，避免碰巧跨分钟。
        var csrf = fetchCsrfToken();
        for (int request = 1; request <= 8; request++) {
            mockMvc.perform(withCsrf(post("/api/v1/auth/register"), csrf)
                    .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist("Retry-After"));
        }
        mockMvc.perform(withCsrf(post("/api/v1/auth/register"), csrf)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "45"));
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
