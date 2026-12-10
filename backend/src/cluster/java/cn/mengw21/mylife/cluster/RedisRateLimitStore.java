package cn.mengw21.mylife.cluster;

import cn.mengw21.mylife.security.SharedRateLimitStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

@Component
@ConditionalOnProperty(name = "mylife.cluster.enabled", havingValue = "true")
class RedisRateLimitStore implements SharedRateLimitStore {

    private static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>("""
        local count = redis.call('INCR', KEYS[1])
        if count == 1 or ARGV[2] == 'true' then redis.call('EXPIRE', KEYS[1], ARGV[1]) end
        return count
        """, Long.class);

    private final StringRedisTemplate redis;
    private final String prefix;

    RedisRateLimitStore(StringRedisTemplate redis, @Value("${mylife.redis-prefix:mylife}") String prefix) {
        this.redis = redis;
        this.prefix = prefix + ":rate:";
    }

    @Override
    public long increment(String key, long seconds, boolean extendExpiry) {
        return redis.execute(INCREMENT, List.of(redisKey(key)), String.valueOf(seconds), String.valueOf(extendExpiry));
    }

    @Override
    public long count(String key) {
        String count = redis.opsForValue().get(redisKey(key));
        return count == null ? 0 : Long.parseLong(count);
    }

    @Override
    public void clear(String key) {
        redis.delete(redisKey(key));
    }

    private String redisKey(String key) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return prefix + HexFormat.of().formatHex(digest.digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
