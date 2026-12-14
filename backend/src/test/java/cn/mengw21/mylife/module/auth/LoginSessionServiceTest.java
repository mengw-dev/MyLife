package cn.mengw21.mylife.module.auth;

import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.LoginSessionService;
import cn.mengw21.mylife.security.LoginAttemptLimiter;
import cn.mengw21.mylife.security.LoginUser;
import cn.mengw21.mylife.security.SessionPrincipalIndex;
import cn.mengw21.mylife.security.SharedRateLimitStore;
import cn.mengw21.mylife.security.TrialLoginUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginSessionServiceTest {

    @Mock ObjectProvider<SessionPrincipalIndex> indexes;
    @Mock UserMapper users;
    @Mock SessionRegistry registry;
    @InjectMocks LoginSessionService sessions;

    @Test
    void sharedSessionsRequireAnActiveAccountAtTheSameVersion() {
        when(indexes.getIfAvailable()).thenReturn(mock(SessionPrincipalIndex.class));
        var original = authentication(new LoginUser(1L, "member", null, List.of()));
        var updated = authentication(new LoginUser(1L, "member", null, List.of(), 1L));
        when(users.selectActiveSessionVersion(1L)).thenReturn(0L, 1L, 1L, null);

        assertTrue(sessions.isSessionVersionCurrent(original));
        assertFalse(sessions.isSessionVersionCurrent(original));
        assertTrue(sessions.isSessionVersionCurrent(updated));
        assertFalse(sessions.isSessionVersionCurrent(updated));
    }

    @Test
    void anonymousLocalAndTrialRequestsDoNotReadAccountVersion() {
        assertTrue(sessions.isSessionVersionCurrent(null));
        assertTrue(sessions.isSessionVersionCurrent(authentication(new LoginUser(1L, "member", null, List.of()))));
        assertTrue(sessions.isSessionVersionCurrent(authentication(new TrialLoginUser(2L, "trial", 3L))));
        verifyNoInteractions(users);
    }

    @Test
    void failureOfOneSessionAfterCommitDoesNotSkipTheRemainingDevice() {
        var first = mock(SessionInformation.class);
        var second = mock(SessionInformation.class);
        when(registry.getAllSessions(any(), eq(false))).thenReturn(List.of(first, second));
        doThrow(new IllegalStateException()).when(first).expireNow();

        TransactionSynchronizationManager.initSynchronization();
        try {
            sessions.expireAccountSessionsAfterCommit(1L);
            verifyNoInteractions(first, second);
            var callback = TransactionSynchronizationManager.getSynchronizations().getFirst();
            assertDoesNotThrow(callback::afterCommit);
            verify(second).expireNow();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void failureToClearSharedCounterDoesNotChangeTheCommittedResult(
        @Mock ObjectProvider<SharedRateLimitStore> stores
    ) {
        var store = mock(SharedRateLimitStore.class);
        when(stores.getIfAvailable()).thenReturn(store);
        doThrow(new IllegalStateException()).when(store).clear("login:member");
        var limiter = new LoginAttemptLimiter(stores);
        assertDoesNotThrow(() -> limiter.resetAfterSuccess("Member"));
    }

    private Authentication authentication(LoginUser user) {
        return UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
    }
}
