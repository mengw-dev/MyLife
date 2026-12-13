package cn.mengw21.mylife.module.trial.security;

import cn.mengw21.mylife.module.auth.service.LoginSessionService;
import cn.mengw21.mylife.module.trial.service.TrialLifecycleService;
import cn.mengw21.mylife.security.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@RequiredArgsConstructor
public class TrialSessionFilter extends OncePerRequestFilter {

    private final TrialLifecycleService lifecycle;
    private final LoginSessionService loginSessions;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return CurrentUser.getTrialTemplateUserId() == null;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if ("POST".equals(request.getMethod()) && "/api/v1/auth/logout".equals(path)) {
            chain.doFilter(request, response);
            return;
        }
        boolean renew = path.startsWith("/api/v1/")
            && !path.startsWith("/api/v1/auth/")
            && !path.startsWith("/api/v1/trial/")
            && !(path.startsWith("/api/v1/media/")
                && (path.endsWith("/content") || path.endsWith("/thumbnail")))
            && !"OPTIONS".equals(request.getMethod());
        if (!lifecycle.validateTrialSession(CurrentUser.requireUserId(), CurrentUser.getTrialTemplateUserId(), renew)) {
            loginSessions.endLoginSession(request, response);
            throw new InsufficientAuthenticationException("体验已结束，请重新进入");
        }
        if ("/api/v1/auth/password".equals(path)) {
            throw new AccessDeniedException("体验账号不能修改密码");
        }
        chain.doFilter(request, response);
    }
}
