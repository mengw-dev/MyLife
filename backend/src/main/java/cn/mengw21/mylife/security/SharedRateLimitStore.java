package cn.mengw21.mylife.security;

public interface SharedRateLimitStore {
    long increment(String key, long seconds, boolean extendExpiry);

    long count(String key);

    void clear(String key);
}
