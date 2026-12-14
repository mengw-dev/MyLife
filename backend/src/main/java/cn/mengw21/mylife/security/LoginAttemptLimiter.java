package cn.mengw21.mylife.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.ObjectProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Locale;

/** 单实例登录失败计数，窗口从最后一次失败开始计算。 */
@Component
@Slf4j
@RequiredArgsConstructor
public class LoginAttemptLimiter {

    private static final int MAX_ATTEMPTS = 5;
    private final ObjectProvider<SharedRateLimitStore> sharedStore;

    private final Cache<String, Integer> failures = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(15))
        .maximumSize(10_000)
        .build();

    public boolean isBlocked(String username) {
        String key = username.toLowerCase(Locale.ROOT);
        var store = sharedStore.getIfAvailable();
        if (store != null) return store.count("login:" + key) >= MAX_ATTEMPTS;
        Integer count = failures.getIfPresent(key);
        return count != null && count >= MAX_ATTEMPTS;
    }

    public void recordFailure(String username) {
        String key = username.toLowerCase(Locale.ROOT);
        var store = sharedStore.getIfAvailable();
        if (store != null) store.increment("login:" + key, 900, true);
        else failures.asMap().merge(key, 1, Integer::sum);
    }

    /** 登录或密码重置已成功，计数清理失败只能等待原窗口到期，不能将成功操作报为失败。 */
    public void resetAfterSuccess(String username) {
        String key = username.toLowerCase(Locale.ROOT);
        var store = sharedStore.getIfAvailable();
        if (store == null) {
            failures.invalidate(key);
            return;
        }
        try {
            store.clear("login:" + key);
        } catch (RuntimeException failure) {
            log.warn("登录失败计数未能清除，将按原窗口过期，原因={}", failure.getClass().getSimpleName());
        }
    }
}
