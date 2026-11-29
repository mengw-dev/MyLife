package cn.mengw21.mylife.security;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Reads the authenticated MyLife user from the Spring Security context. */
public final class CurrentUser {

    private CurrentUser() {
    }

    /**
     * 获取当前登录用户
     *
     * @return 未登录或主体类型不匹配时返回 null
     */
    private static LoginUser findAuthenticatedPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof LoginUser loginUser ? loginUser : null;
    }

    /**
     * 获取当前登录用户 ID
     *
     * @return 未登录时返回 null
     */
    public static Long getUserId() {
        LoginUser principal = findAuthenticatedPrincipal();
        return principal == null ? null : principal.getId();
    }

    public static Long getTrialTemplateUserId() {
        return findAuthenticatedPrincipal() instanceof TrialLoginUser trialUser
            ? trialUser.getTemplateUserId()
            : null;
    }

    public static long requireUserId() {
        Long userId = getUserId();
        if (userId == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "未登录或登录已过期");
        }
        return userId;
    }
}
