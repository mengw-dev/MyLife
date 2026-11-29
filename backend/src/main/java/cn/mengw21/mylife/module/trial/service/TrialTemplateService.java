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
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrialTemplateService {

    private final TrialProperties properties;
    private final UserMapper userMapper;

    public TrialTemplatesVO listAvailableTemplates() {
        List<TrialTemplatesVO.Template> templates = findAvailableTemplates().stream()
            .map(template -> new TrialTemplatesVO.Template(template.key(), template.name()))
            .toList();
        return new TrialTemplatesVO(properties.enabled() && !templates.isEmpty(), templates);
    }

    public Template selectTemplate(String templateKey) {
        if (!properties.enabled()) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验功能未开放");
        }
        List<Template> available = findAvailableTemplates();
        if (templateKey == null && !available.isEmpty()) {
            return available.get(ThreadLocalRandom.current().nextInt(available.size()));
        }
        return available.stream()
            .filter(template -> template.key().equals(templateKey))
            .findFirst()
            .orElseThrow(() -> new BusinessException(ApiResponse.NOT_FOUND, "体验模板不可用"));
    }

    private List<Template> findAvailableTemplates() {
        if (!properties.enabled()) {
            return List.of();
        }
        List<Template> configured = properties.templates().stream()
            .filter(template -> template.userId() != null && template.userId() > 0)
            .filter(template -> template.key() != null && template.key().matches("[a-z0-9][a-z0-9-]{0,63}"))
            .filter(template -> template.name() != null && !template.name().isBlank())
            .toList();
        if (configured.isEmpty()) {
            return List.of();
        }

        var ids = configured.stream().map(Template::userId).collect(Collectors.toSet());
        var availableIds = userMapper.selectList(
            Wrappers.<User>lambdaQuery()
                .select(User::getId)
                .in(User::getId, ids)
                .eq(User::getStatus, User.STATUS_ACTIVE)
                .isNull(User::getTrialTemplateUserId)
        ).stream().map(User::getId).collect(Collectors.toSet());

        return configured.stream().filter(template -> availableIds.contains(template.userId())).toList();
    }
}
