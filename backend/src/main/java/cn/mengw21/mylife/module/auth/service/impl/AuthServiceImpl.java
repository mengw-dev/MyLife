package cn.mengw21.mylife.module.auth.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.module.auth.dto.RegisterRequest;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final AccountWriteLock accountWriteLock;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final LoginSessionService loginSessionService;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final AccountService accountService;
    private final TrialLifecycleService trialLifecycleService;
    private final PlatformTransactionManager transactionManager;

    @Value("${mylife.registration-enabled:false}")
    private boolean registrationEnabled;

    @Value("${mylife.registration-invite-required:false}")
    private boolean registrationInviteRequired;

    @Value("${mylife.registration-invite-code:}")
    private String registrationInviteCode;

    @Override
    public boolean isRegistrationEnabled() {
        return registrationEnabled && (!registrationInviteRequired
            || (registrationInviteCode.length() >= 24 && registrationInviteCode.length() <= 128));
    }

    @Override
    public boolean isRegistrationInviteRequired() {
        return registrationInviteRequired;
    }

    @Override
    @Transactional
    public UserVO register(RegisterRequest request) {
        if (!isRegistrationEnabled()) {
            throw new BusinessException(ApiResponse.REGISTRATION_CLOSED, "注册暂未开放，请使用已分配的账号");
        }
        if (registrationInviteRequired && (request.inviteCode() == null || !MessageDigest.isEqual(
            registrationInviteCode.getBytes(StandardCharsets.UTF_8),
            request.inviteCode().getBytes(StandardCharsets.UTF_8)
        ))) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "邀请码无效");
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
        String nickname = request.nickname();
        user.setNickname(nickname == null || nickname.isBlank() ? null : nickname.strip());
        // 兼容旧版注册参数；没有业务用途的邮箱不再写入数据库。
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
            account = new TransactionTemplate(transactionManager)
                .execute(status -> establishSession(authentication, principal, httpRequest, httpResponse));
        } catch (SessionAuthenticationException e) {
            throw new BusinessException(ApiResponse.CONFLICT, "无法建立新的设备会话，请重新登录");
        } catch (BadCredentialsException e) {
            loginAttemptLimiter.recordFailure(request.username());
            // 统一提示，不区分"用户不存在"与"密码错误"，防止用户名枚举
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "用户名或密码错误");
        }

        // 最后登录时间用于记录，更新失败仍保留已建立的会话。
        loginAttemptLimiter.resetAfterSuccess(request.username());
        tryUpdateLastLoginAt(account.id());
        return account;
    }

    private UserVO establishSession(
        Authentication authentication,
        LoginUser principal,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        // BCrypt 比对发生在锁外。登记会话时检查密码快照，防止改密期间使用已过期的认证结果。
        accountWriteLock.lockUser(principal.getId());
        User user = accountService.requireUserById(principal.getId());
        if (!user.getPasswordHash().equals(principal.getPassword())
            || user.getSessionVersion() != principal.getSessionVersion()
            || !Integer.valueOf(User.STATUS_ACTIVE).equals(user.getStatus())) {
            throw new BadCredentialsException("账号凭据已变化");
        }
        loginSessionService.establishLoginSession(authentication, request, response);
        return UserVO.from(user);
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
