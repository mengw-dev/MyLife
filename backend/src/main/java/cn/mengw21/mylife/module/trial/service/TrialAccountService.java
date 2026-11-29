package cn.mengw21.mylife.module.trial.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TrialAccountService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public long createTrialAccount(long templateUserId, Duration idleTimeout) {
        if (idleTimeout.isZero() || idleTimeout.isNegative()) {
            throw new IllegalArgumentException("体验空闲时限必须大于零");
        }

        User templateUser = userMapper.selectById(templateUserId);
        if (templateUser == null
            || !Integer.valueOf(User.STATUS_ACTIVE).equals(templateUser.getStatus())
            || templateUser.getTrialTemplateUserId() != null) {
            throw new BusinessException(ApiResponse.NOT_FOUND, "体验模板不可用");
        }

        User trialUser = new User();
        trialUser.setUsername(UUID.randomUUID().toString().replace("-", ""));
        trialUser.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        trialUser.setNickname("体验访客");
        trialUser.setStatus(User.STATUS_ACTIVE);
        trialUser.setTrialTemplateUserId(templateUserId);
        trialUser.setTrialExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plus(idleTimeout));

        userMapper.insert(trialUser);
        return trialUser.getId();
    }
}
