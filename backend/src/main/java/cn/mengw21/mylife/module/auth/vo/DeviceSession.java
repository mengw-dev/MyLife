package cn.mengw21.mylife.module.auth.vo;

import java.time.Instant;

/** 对外只返回设备键，不返回会话凭据。 */
public record DeviceSession(
    String key,
    Instant lastActiveAt,
    boolean current
) {
}
