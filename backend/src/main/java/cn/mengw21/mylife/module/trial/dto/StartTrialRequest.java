package cn.mengw21.mylife.module.trial.dto;

import jakarta.validation.constraints.Pattern;

public record StartTrialRequest(
    @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,63}", message = "体验模板标识无效")
    String templateKey
) {
}
