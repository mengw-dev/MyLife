package cn.mengw21.mylife.security;

import cn.mengw21.mylife.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 请求此端点后，前端可用返回的令牌提交写请求。 */
@RestController
@RequestMapping("/api/v1/auth")
public class CsrfController {

    /**
     * 获取 CSRF Token（匿名可访问，见 SecurityConfig.PUBLIC_PATHS）
     */
    @SecurityRequirements
    @GetMapping("/csrf")
    public ApiResponse<Map<String, String>> csrf(CsrfToken csrfToken) {
        return ApiResponse.success(Map.of("token", csrfToken.getToken()));
    }
}
