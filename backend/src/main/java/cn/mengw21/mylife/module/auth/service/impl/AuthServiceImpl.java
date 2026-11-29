package cn.mengw21.mylife.module.auth.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.module.auth.dto.RegisterRequest;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.AuthService;
import cn.mengw21.mylife.module.auth.service.BcryptPasswordPolicy;
import cn.mengw21.mylife.module.auth.service.LoginSessionService;
import cn.mengw21.mylife.module.auth.service.account.AccountService;
import cn.mengw21.mylife.module.auth.vo.UserVO;
import cn.mengw21.mylife.module.trial.service.TrialLifecycleService;
import cn.mengw21.mylife.security.CurrentUser;
import cn.mengw21.mylife.security.LoginAttemptLimiter;
import cn.mengw21.mylife.security.LoginUser;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.session.SessionAuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final LoginSessionService loginSessionService;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final AccountService accountService;
    private final TrialLifecycleService trialLifecycleService;

    @Value("${mylife.registration-enabled:false}")
    private boolean registrationEnabled;

    @Override
    public boolean isRegistrationEnabled() {
        return registrationEnabled;
    }

    @Override
    @Transactional
    public UserVO register(RegisterRequest request) {
        if (!isRegistrationEnabled()) {
            throw new BusinessException(ApiResponse.REGISTRATION_CLOSED, "注册暂未开放，请使用已分配的账号");
        }
        BcryptPasswordPolicy.requireSupportedByteLength(request.password());
        Long exists = userMapper.selectCount(
            Wrappers.<User>lambdaQuery().eq(User::getUsername, request.username())
        );
        if (exists > 0) {
            throw new BusinessException(ApiResponse.CONFLICT, "用户名已被注册");
        }

        User user = new User();
        user.setUsername(request.username());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(request.nickname());
        user.setEmail(request.email());
        user.setStatus(User.STATUS_ACTIVE);
        userMapper.insert(user);

        log.info("新用户注册: username={}, userId={}", request.username(), user.getId());
        return UserVO.from(user);
    }

    @Override
    public UserVO login(
        LoginRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        if (loginAttemptLimiter.isBlocked(request.username())) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "登录尝试次数过多，请 15 分钟后再试");
        }

        UserVO account;
        try {
            if (BcryptPasswordPolicy.exceedsMaximumBytes(request.password())) {
                throw new BadCredentialsException("密码超过编码长度限制");
            }
            Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password())
            );
            LoginUser principal = (LoginUser) authentication.getPrincipal();
            account = UserVO.from(accountService.requireUserById(principal.getId()));
            loginSessionService.establishLoginSession(authentication, httpRequest, httpResponse);
        } catch (SessionAuthenticationException e) {
            throw new BusinessException(ApiResponse.CONFLICT, "该账号已在其他设备登录");
        } catch (BadCredentialsException e) {
            loginAttemptLimiter.recordFailure(request.username());
            // 统一提示，不区分"用户不存在"与"密码错误"，防止用户名枚举
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "用户名或密码错误");
        }

        // 最后登录时间用于记录，更新失败仍保留已建立的会话。
        loginAttemptLimiter.reset(request.username());
        tryUpdateLastLoginAt(account.id());
        return account;
    }

    @Override
    public void logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            trialLifecycleService.endTrial(CurrentUser.requireUserId());
        }
        loginSessionService.endLoginSession(httpRequest, httpResponse);
    }

    @Override
    public UserVO getCurrentUser() {
        return UserVO.from(accountService.requireUserById(CurrentUser.requireUserId()));
    }

    /**
     * 登录成功后刷新 last_login_at（UTC）
     */
    private void tryUpdateLastLoginAt(Long userId) {
        try {
            userMapper.update(
                null,
                Wrappers.<User>lambdaUpdate()
                    .eq(User::getId, userId)
                    .set(User::getLastLoginAt, LocalDateTime.now(ZoneOffset.UTC))
            );
        } catch (DataAccessException e) {
            log.warn("更新最后登录时间失败，userId={}", userId, e);
        }
    }
}
