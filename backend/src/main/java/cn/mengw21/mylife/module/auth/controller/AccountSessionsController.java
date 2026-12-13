package cn.mengw21.mylife.module.auth.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.service.account.AccountSessionService;
import cn.mengw21.mylife.module.auth.vo.DeviceSession;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth/sessions")
@RequiredArgsConstructor
public class AccountSessionsController {

    private final AccountSessionService sessions;

    @GetMapping
    public ApiResponse<List<DeviceSession>> list(HttpServletRequest request) {
        return ApiResponse.success(sessions.list(currentSessionId(request)));
    }

    @DeleteMapping("/{key}")
    public ApiResponse<Void> revoke(HttpServletRequest request, @PathVariable String key) {
        sessions.revoke(currentSessionId(request), key);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/others")
    public ApiResponse<Void> revokeOthers(HttpServletRequest request) {
        sessions.revokeOthers(currentSessionId(request));
        return ApiResponse.success(null);
    }

    private String currentSessionId(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "未登录或登录已过期");
        }
        return session.getId();
    }
}
