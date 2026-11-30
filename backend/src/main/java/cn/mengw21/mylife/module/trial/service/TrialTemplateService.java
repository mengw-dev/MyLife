package cn.mengw21.mylife.module.trial.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.trial.config.TrialProperties;
import cn.mengw21.mylife.module.trial.config.TrialProperties.Template;
import cn.mengw21.mylife.module.trial.vo.TrialTemplatesVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class TrialTemplateService {

    private static final Pattern TEMPLATE_KEY_PATTERN = Pattern.compile("[a-z0-9][a-z0-9-]{0,63}");

    private final TrialProperties properties;
    private final UserMapper userMapper;

    public TrialTemplatesVO listAvailableTemplates() {
        List<TrialTemplatesVO.Template> templates = findAvailableTemplates(null).stream()
            .map(template -> new TrialTemplatesVO.Template(template.key(), template.name()))
            .toList();
        return new TrialTemplatesVO(!templates.isEmpty(), templates);
    }

    public long selectTemplateUserId(String templateKey) {
        if (!properties.enabled()) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验功能未开放");
        }

        List<AvailableTemplate> available = findAvailableTemplates(null);
        if (templateKey == null && !available.isEmpty()) {
            return available.get(ThreadLocalRandom.current().nextInt(available.size())).userId();
        }
        return available.stream()
            .filter(template -> template.key().equals(templateKey))
            .mapToLong(AvailableTemplate::userId)
            .findFirst()
            .orElseThrow(() -> new BusinessException(ApiResponse.NOT_FOUND, "体验模板不可用"));
    }

    public boolean isAvailableTemplateUser(long templateUserId) {
        return !findAvailableTemplates(templateUserId).isEmpty();
    }

    private List<AvailableTemplate> findAvailableTemplates(Long templateUserId) {
        if (!properties.enabled()) {
            return List.of();
        }

        List<Template> configured = properties.templates().stream()
            .filter(template -> template.userId() == null || template.userId() > 0)
            .filter(template -> template.key() != null && TEMPLATE_KEY_PATTERN.matcher(template.key()).matches())
            .filter(template -> template.name() != null && !template.name().isBlank())
            .toList();
        if (configured.isEmpty()) {
            return List.of();
        }

        List<Long> configuredUserIds = configured.stream()
            .map(Template::userId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();
        List<String> storedTemplateKeys = configured.stream()
            .filter(template -> template.userId() == null)
            .map(Template::key)
            .distinct()
            .toList();
        List<User> templateUsers = userMapper.selectList(
            Wrappers.<User>lambdaQuery()
                .select(User::getId, User::getTrialTemplateKey)
                .eq(User::getStatus, User.STATUS_ACTIVE)
                .isNull(User::getTrialTemplateUserId)
                .eq(templateUserId != null, User::getId, templateUserId)
                // 按显式配置的账号 ID 或内置标识匹配，两个分支共用上方的账号限制。
                .and(accounts -> accounts
                    .in(!configuredUserIds.isEmpty(), User::getId, configuredUserIds)
                    .or(!configuredUserIds.isEmpty() && !storedTemplateKeys.isEmpty())
                    .in(!storedTemplateKeys.isEmpty(), User::getTrialTemplateKey, storedTemplateKeys))
        );

        return configured.stream()
            .flatMap(template -> templateUsers.stream()
                .filter(user -> matchesTemplateAccount(template, user))
                .map(user -> new AvailableTemplate(template.key(), template.name(), user.getId())))
            .toList();
    }

    private boolean matchesTemplateAccount(Template template, User user) {
        if (template.userId() != null) {
            return template.userId().equals(user.getId());
        }
        return template.key().equals(user.getTrialTemplateKey());
    }

    private record AvailableTemplate(
        String key,
        String name,
        long userId
    ) {
    }
}
