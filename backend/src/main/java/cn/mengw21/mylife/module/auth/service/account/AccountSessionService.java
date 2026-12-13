package cn.mengw21.mylife.module.auth.service.account;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.vo.DeviceSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AccountSessionService {

    private final SessionRegistry registry;

    public List<DeviceSession> list(String currentId) {
        return ownedSessions().stream()
            .sorted(Comparator.comparing(SessionInformation::getLastRequest).reversed())
            .map(session -> new DeviceSession(sessionKey(session), session.getLastRequest().toInstant(),
                currentId.equals(session.getSessionId())))
            .toList();
    }

    public void revoke(String currentId, String key) {
        for (var session : ownedSessions()) {
            if (sessionKey(session).equals(key)) {
                if (currentId.equals(session.getSessionId())) {
                    throw new BusinessException(ApiResponse.PARAM_ERROR, "请使用退出登录结束当前设备会话");
                }
                session.expireNow();
                return;
            }
        }
        throw new BusinessException(ApiResponse.NOT_FOUND, "会话不存在或已经结束");
    }

    public void revokeOthers(String currentId) {
        ownedSessions().stream().filter(session -> !currentId.equals(session.getSessionId()))
            .forEach(SessionInformation::expireNow);
    }

    private List<SessionInformation> ownedSessions() {
        var principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return registry.getAllSessions(principal, false);
    }

    private static String sessionKey(SessionInformation session) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(session.getSessionId().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
