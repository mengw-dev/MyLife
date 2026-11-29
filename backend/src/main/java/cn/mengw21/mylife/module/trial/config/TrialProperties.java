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
        templates = templates == null ? List.of() : List.copyOf(templates);
    }

    public record Template(
        String key,
        String name,
        Long userId
    ) {
    }
}
