package cn.mengw21.mylife.module.trial.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.LoginSessionService;
import cn.mengw21.mylife.module.auth.vo.UserVO;
import cn.mengw21.mylife.module.trial.config.TrialProperties;
import cn.mengw21.mylife.security.CurrentUser;
import cn.mengw21.mylife.security.TrialLoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TrialLoginService {

    private final TrialProperties properties;
    private final TrialTemplateService templates;
    private final TrialAccountService trialAccounts;
    private final TrialLifecycleService lifecycle;
    private final LoginSessionService loginSessions;
    private final UserMapper userMapper;

    public UserVO startTrial(
        String templateKey,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        if (CurrentUser.getUserId() != null) {
            throw new BusinessException(ApiResponse.CONFLICT, "请先退出当前账号");
        }
        long templateUserId = templates.selectTemplateUserId(templateKey);
        long userId = trialAccounts.createTrialAccount(templateUserId, properties.idleTimeout());
        try {
            var user = userMapper.selectById(userId);
            if (user == null) {
                throw new BusinessException(ApiResponse.UNAUTHORIZED, "体验账号已失效");
            }

            // 账号落库后才登记会话，后续请求以这次创建的临时账号为当前用户。
            var principal = new TrialLoginUser(userId, user.getUsername(), templateUserId);
            var authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal,
                null,
                principal.getAuthorities()
            );
            loginSessions.establishLoginSession(authentication, request, response);
            request.getSession().setMaxInactiveInterval(properties.sessionTimeoutSeconds());
            return UserVO.from(user);
        } catch (RuntimeException exception) {
            try {
                lifecycle.endTrial(userId);
            } catch (RuntimeException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
    }
}
