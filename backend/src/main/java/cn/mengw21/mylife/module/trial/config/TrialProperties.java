package cn.mengw21.mylife.module.trial.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties("mylife.trial")
public record TrialProperties(
    boolean enabled,
    Duration idleTimeout,
    List<Template> templates
) {
    public TrialProperties {
        idleTimeout = idleTimeout == null ? Duration.ofMinutes(30) : idleTimeout;
        if (idleTimeout.isZero() || idleTimeout.isNegative()) {
            throw new IllegalArgumentException("体验空闲时限必须大于零");
        }
        if (idleTimeout.compareTo(Duration.ofSeconds(Integer.MAX_VALUE)) > 0) {
            throw new IllegalArgumentException("体验空闲时限超过会话支持的范围");
        }
        templates = templates == null ? List.of() : List.copyOf(templates);
    }

    /** Servlet 会话按整秒过期，向上取整以免提前退出；精确期限仍以数据库为准。 */
    public int sessionTimeoutSeconds() {
        return Math.toIntExact(idleTimeout.getSeconds() + (idleTimeout.getNano() == 0 ? 0 : 1));
    }

    public record Template(
        String key,
        String name,
        Long userId
    ) {
    }
}
