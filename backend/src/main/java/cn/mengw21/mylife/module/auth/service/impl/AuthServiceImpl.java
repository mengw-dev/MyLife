package cn.mengw21.mylife.module.auth.service.impl;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.dto.ChangePasswordRequest;
import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.module.auth.dto.RegisterRequest;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.AuthService;
import cn.mengw21.mylife.module.auth.service.UserCleanupService;
import cn.mengw21.mylife.module.auth.vo.UserVO;
import cn.mengw21.mylife.security.CurrentUser;
import cn.mengw21.mylife.security.LoginAttemptLimiter;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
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

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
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
    @Transactional
    public UserVO register(RegisterRequest request) {
        if (!registrationEnabled) {
            throw new BusinessException(ApiResponse.REGISTRATION_CLOSED, "注册暂未开放，请使用已分配的账号");
        }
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

        try {
            Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password())
            );
            sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);

            // 自定义登录需要显式保存认证上下文，供后续请求恢复登录状态。
            SecurityContext context = SecurityContextHolder.getContextHolderStrategy().createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.getContextHolderStrategy().setContext(context);
            securityContextRepository.saveContext(context, httpRequest, httpResponse);
        } catch (SessionAuthenticationException e) {
            throw new BusinessException(ApiResponse.CONFLICT, "该账号已在其他设备登录");
        } catch (AuthenticationException e) {
            loginAttemptLimiter.recordFailure(request.username());
            // 统一提示，不区分"用户不存在"与"密码错误"，防止用户名枚举
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "用户名或密码错误");
        }

        // 最后登录时间用于记录，更新失败仍保留已建立的会话。
        loginAttemptLimiter.reset(request.username());
        updateLastLoginAt(request.username());

        return getCurrentUser();
    }

    @Override
    public void logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null) {
            new SecurityContextLogoutHandler().logout(httpRequest, httpResponse, authentication);
        }
        new CsrfLogoutHandler(csrfTokens).logout(httpRequest, httpResponse, authentication);
    }

    @Override
    @Transactional
    public UserVO updateNickname(String nickname) {
        userMapper.update(null, Wrappers.<User>lambdaUpdate()
            .eq(User::getId, CurrentUser.requireUserId()).set(User::getNickname, nickname));
        return getCurrentUser();
    }

    @Override
    public UserVO getCurrentUser() {
        Long userId = CurrentUser.requireUserId();
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "用户不存在，请重新登录");
        }
        return UserVO.from(user);
    }

    @Override
    @Transactional
    public void changePassword(ChangePasswordRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        User user = requireCurrentUserAccount();
        if (!passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "原密码错误");
        }

        userMapper.update(null, Wrappers.<User>lambdaUpdate().eq(User::getId, user.getId())
            .set(User::getPasswordHash, passwordEncoder.encode(request.newPassword())));

        logout(httpRequest, httpResponse);
    }

    @Override
    @Transactional
    public void deleteAccount(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        Long userId = CurrentUser.requireUserId();
        if (userMapper.selectUserIdForUpdate(userId) == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "账号已失效，请重新登录");
        }

        // 先按依赖顺序清理全部个人数据与媒体文件
        userCleanupService.cleanupAllUserData(userId);

        userMapper.deleteById(userId);
        logout(httpRequest, httpResponse);

        log.info("账号已注销: userId={}", userId);
    }

    /**
     * 当前登录用户实体（附带存在性校验）
     */
    private User requireCurrentUserAccount() {
        Long userId = CurrentUser.requireUserId();
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "用户不存在，请重新登录");
        }
        return user;
    }

    /**
     * 登录成功后刷新 last_login_at（UTC）
     */
    private void updateLastLoginAt(String username) {
        User user = userMapper.selectOne(
            Wrappers.<User>lambdaQuery().eq(User::getUsername, username)
        );
        if (user != null) {
            userMapper.update(null, Wrappers.<User>lambdaUpdate().eq(User::getId, user.getId())
                .set(User::getLastLoginAt, LocalDateTime.now(ZoneOffset.UTC)));
        }
    }
}
