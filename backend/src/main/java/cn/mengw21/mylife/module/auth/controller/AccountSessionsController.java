package cn.mengw21.mylife.module.auth.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

@RestController
@RequestMapping("/api/v1/auth/sessions")
@RequiredArgsConstructor
public class AccountSessionsController {

    private final SessionRegistry registry;

    @GetMapping
    public ApiResponse<List<DeviceSession>> list(HttpServletRequest request) {
        String currentId = request.getSession(false).getId();
        var sessions = ownedSessions().stream()
            .sorted(Comparator.comparing(SessionInformation::getLastRequest).reversed())
            .map(session -> new DeviceSession(sessionKey(session), session.getLastRequest().toInstant(),
                currentId.equals(session.getSessionId())))
            .toList();
        return ApiResponse.success(sessions);
    }

    @DeleteMapping("/{key}")
    public ApiResponse<Void> revoke(HttpServletRequest request, @PathVariable String key) {
        String currentId = request.getSession(false).getId();
        for (var session : ownedSessions()) {
            if (sessionKey(session).equals(key)) {
                if (currentId.equals(session.getSessionId())) {
                    throw new BusinessException(ApiResponse.PARAM_ERROR, "请使用退出登录结束当前设备会话");
                }
                session.expireNow();
                return ApiResponse.success(null);
            }
        }
        throw new BusinessException(ApiResponse.NOT_FOUND, "会话不存在或已经结束");
    }

    @DeleteMapping("/others")
    public ApiResponse<Void> revokeOthers(HttpServletRequest request) {
        String currentId = request.getSession(false).getId();
        ownedSessions().stream().filter(session -> !currentId.equals(session.getSessionId()))
            .forEach(SessionInformation::expireNow);
        return ApiResponse.success(null);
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

    public record DeviceSession(
        String key,
        Instant lastActiveAt,
        boolean current
    ) {
    }
}
