package cn.mengw21.mylife.module.auth.service;

import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.security.LoginUser;
import cn.mengw21.mylife.security.SessionPrincipalIndex;
import cn.mengw21.mylife.security.TrialLoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class LoginSessionService {

    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;
    private final CookieCsrfTokenRepository csrfTokens;
    private final SessionRegistry sessionRegistry;
    private final ObjectProvider<SessionPrincipalIndex> principalIndex;
    private final UserMapper users;

    /** 共享会话的物理撤销可能延迟；普通账号另按数据库中的凭据版本校验。 */
    public boolean isSessionVersionCurrent(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser user)
            || user instanceof TrialLoginUser || principalIndex.getIfAvailable() == null) {
            return true;
        }
        Long current = users.selectActiveSessionVersion(user.getId());
        return current != null && current == user.getSessionVersion();
    }

    public void establishLoginSession(
        Authentication authentication,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        Authentication sessionAuthentication = authentication;
        if (authentication.getPrincipal() instanceof LoginUser principal) {
            LoginUser identity = principal instanceof TrialLoginUser ? principal :
                new LoginUser(principal.getId(), principal.getUsername(), null, principal.getAuthorities(),
                    principal.getSessionVersion());
            sessionAuthentication = UsernamePasswordAuthenticationToken.authenticated(identity, null, identity.getAuthorities());
        }
        sessionAuthenticationStrategy.onAuthentication(sessionAuthentication, request, response);
        if (sessionAuthentication.getPrincipal() instanceof LoginUser principal) {
            principalIndex.ifAvailable(index -> index.register(request.getSession(), principal.getId()));
        }

        SecurityContext context = SecurityContextHolder.getContextHolderStrategy().createEmptyContext();
        context.setAuthentication(sessionAuthentication);
        securityContextRepository.saveContext(context, request, response);
        SecurityContextHolder.getContextHolderStrategy().setContext(context);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            String sessionId = request.getSession(false).getId();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        sessionRegistry.removeSessionInformation(sessionId);
                        endLoginSession(request, response, authentication);
                    }
                }
            });
        }
    }

    public void endLoginSession(HttpServletRequest request, HttpServletResponse response) {
        endLoginSession(request, response, SecurityContextHolder.getContext().getAuthentication());
    }

    /** 数据库提交后再使会话失效，回滚时原会话仍可用。 */
    public void endLoginSessionAfterCommit(
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        var existingSessions = sessionRegistry.getAllSessions(authentication.getPrincipal(), false);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                expireCommittedSessions(existingSessions);
                try {
                    endLoginSession(request, response, authentication);
                } catch (RuntimeException failure) {
                    SecurityContextHolder.clearContext();
                    log.warn("账号变更已提交，当前会话注销未完成，原因={}", failure.getClass().getSimpleName());
                }
            }
        });
    }

    public void expireAccountSessionsAfterCommit(long userId) {
        var sessions = sessionRegistry.getAllSessions(new LoginUser(userId, "", null, null), false);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                expireCommittedSessions(sessions);
            }
        });
    }

    private void expireCommittedSessions(List<SessionInformation> sessions) {
        for (var session : sessions) {
            try {
                session.expireNow();
            } catch (RuntimeException failure) {
                // 共享会话由请求入口的数据库版本校验兜底，单个会话故障不应跳过其余设备。
                log.warn("账号变更已提交，有设备会话未能标记过期，原因={}", failure.getClass().getSimpleName());
            }
        }
    }

    private void endLoginSession(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication != null) {
            new SecurityContextLogoutHandler().logout(request, response, authentication);
        }
        new CsrfLogoutHandler(csrfTokens).logout(request, response, authentication);
    }
}
