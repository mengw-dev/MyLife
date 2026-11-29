package cn.mengw21.mylife.module.trial.vo;

import java.util.List;

public record TrialTemplatesVO(
    boolean enabled,
    List<Template> templates
) {
    public record Template(
        String key,
        String name
    ) {
    }
}
