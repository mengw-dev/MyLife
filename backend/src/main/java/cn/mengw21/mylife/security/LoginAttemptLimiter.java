package cn.mengw21.mylife.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

/** 单实例登录失败计数，窗口从最后一次失败开始计算。 */
@Component
public class LoginAttemptLimiter {

    private static final int MAX_ATTEMPTS = 5;

    private final Cache<String, Integer> failures = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(15))
        .maximumSize(10_000)
        .build();

    public boolean isBlocked(String username) {
        Integer count = failures.getIfPresent(username.toLowerCase(Locale.ROOT));
        return count != null && count >= MAX_ATTEMPTS;
    }

    public void recordFailure(String username) {
        failures.asMap().merge(username.toLowerCase(Locale.ROOT), 1, Integer::sum);
    }

    public void reset(String username) {
        failures.invalidate(username.toLowerCase(Locale.ROOT));
    }
}
