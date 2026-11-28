package cn.mengw21.mylife.module.auth.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.dto.ChangePasswordRequest;
import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.module.auth.dto.RegisterRequest;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.auth.service.AuthService;
import cn.mengw21.mylife.module.auth.service.UserCleanupService;
import cn.mengw21.mylife.module.auth.vo.UserVO;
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
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationException;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private final UserMapper userMapper;
    private final AccountWriteLock accountWriteLock;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final UserCleanupService userCleanupService;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final CookieCsrfTokenRepository csrfTokens;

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
        requireSupportedPasswordLength(request.password());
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
    public UserVO login(LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        if (loginAttemptLimiter.isBlocked(request.username())) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "登录尝试次数过多，请 15 分钟后再试");
        }

        UserVO account;
        try {
            if (exceedsPasswordByteLimit(request.password())) {
                throw new BadCredentialsException("密码超过编码长度限制");
            }
            Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password())
            );
            LoginUser principal = (LoginUser) authentication.getPrincipal();
            account = UserVO.from(requireUserById(principal.getId()));
            sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);

            // 自定义登录需要显式保存认证上下文，供后续请求恢复登录状态。
            SecurityContext context = SecurityContextHolder.getContextHolderStrategy().createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.getContextHolderStrategy().setContext(context);
            securityContextRepository.saveContext(context, httpRequest, httpResponse);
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
        logout(httpRequest, httpResponse, SecurityContextHolder.getContext().getAuthentication());
    }

    private void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication != null) {
            new SecurityContextLogoutHandler().logout(request, response, authentication);
        }
        new CsrfLogoutHandler(csrfTokens).logout(request, response, authentication);
    }

    @Override
    @Transactional
    public UserVO updateNickname(String nickname) {
        userMapper.update(new User(), Wrappers.<User>lambdaUpdate()
            .eq(User::getId, CurrentUser.requireUserId()).set(User::getNickname, nickname));
        return getCurrentUser();
    }

    @Override
    public UserVO getCurrentUser() {
        return UserVO.from(requireUserById(CurrentUser.requireUserId()));
    }

    @Override
    @Transactional
    public void changePassword(ChangePasswordRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        requireSupportedPasswordLength(request.newPassword());
        long userId = accountWriteLock.lockCurrentUser();
        User user = requireUserById(userId);
        if (exceedsPasswordByteLimit(request.oldPassword()) || !passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "原密码错误");
        }

        userMapper.update(new User(), Wrappers.<User>lambdaUpdate().eq(User::getId, userId)
            .set(User::getPasswordHash, passwordEncoder.encode(request.newPassword())));

        scheduleLogoutAfterCommit(httpRequest, httpResponse);
    }

    @Override
    @Transactional
    public void deleteAccount(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        long userId = accountWriteLock.lockCurrentUser();

        // 先按外键依赖删除业务数据，照片文件在提交之后清理
        userCleanupService.deleteUserOwnedData(userId);

        userMapper.deleteById(userId);
        scheduleLogoutAfterCommit(httpRequest, httpResponse);
    }

    private void scheduleLogoutAfterCommit(HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                logout(request, response, authentication);
            }
        });
    }

    private void requireSupportedPasswordLength(String password) {
        if (exceedsPasswordByteLimit(password)) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "密码的 UTF-8 编码长度不能超过 72 字节");
        }
    }

    private boolean exceedsPasswordByteLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES;
    }

    private User requireUserById(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "用户不存在，请重新登录");
        }
        return user;
    }

    /**
     * 登录成功后刷新 last_login_at（UTC）
     */
    private void tryUpdateLastLoginAt(Long userId) {
        try {
            userMapper.update(null, Wrappers.<User>lambdaUpdate().eq(User::getId, userId)
                .set(User::getLastLoginAt, LocalDateTime.now(ZoneOffset.UTC)));
        } catch (DataAccessException e) {
            log.warn("更新最后登录时间失败，userId={}", userId, e);
        }
    }
}
