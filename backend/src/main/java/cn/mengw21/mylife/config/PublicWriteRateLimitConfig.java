package cn.mengw21.mylife.config;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.security.SharedRateLimitStore;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.HandlerMapping;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;

/** 限制单实例公开写入端点的请求速率，按客户端地址和端点分别计数。 */
@Configuration
@RequiredArgsConstructor
public class PublicWriteRateLimitConfig implements WebMvcConfigurer {

    private static final Map<String, Integer> REQUESTS_PER_MINUTE = Map.of(
        "/api/v1/auth/login", 30,
        "/api/v1/auth/register", 8,
        "/api/v1/auth/password/reset", 10,
        "/api/v1/trial/session", 12
    );
    private final ObjectProvider<SharedRateLimitStore> sharedStore;
    private final ObjectProvider<Clock> clocks;

    private final Cache<ClientEndpoint, Window> requests = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(2))
        .maximumSize(20_000)
        .build();

    @Value("${mylife.public-write-limit-enabled:true}")
    private boolean enabled;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        if (enabled) {
            registry.addInterceptor(new HandlerInterceptor() {
                @Override
                public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                    if (HttpMethod.POST.matches(request.getMethod())) {
                        limitPublicWrite(request, response);
                    }
                    return true;
                }
            }).addPathPatterns(REQUESTS_PER_MINUTE.keySet().toArray(String[]::new));
        }
    }

    private void limitPublicWrite(HttpServletRequest request, HttpServletResponse response) {
        String path = (String) request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        int maximum = REQUESTS_PER_MINUTE.get(path);
        long now = clocks.getIfAvailable(Clock::systemUTC).instant().getEpochSecond();
        long windowStart = now - now % 60;
        var client = new ClientEndpoint(request.getRemoteAddr(), path);
        var store = sharedStore.getIfAvailable();
        long count = store == null
            ? requests.asMap().compute(client, (key, previous) ->
                previous == null || previous.startedAt() != windowStart
                    ? new Window(windowStart, 1)
                    : new Window(windowStart, Math.min(previous.count() + 1, maximum + 1))).count()
            : store.increment("public:" + client.address() + ":" + path + ":" + windowStart, 120, false);
        if (count > maximum) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(windowStart + 60 - now));
            throw new BusinessException(ApiResponse.TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试");
        }
    }

    private record ClientEndpoint(
        String address,
        String path
    ) {
    }

    private record Window(
        long startedAt,
        int count
    ) {
    }
}
