package cn.mengw21.mylife.module.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "用户登录请求")
public record LoginRequest(

    @Schema(description = "登录名", example = "testuser")
    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = RegisterRequest.USERNAME_PATTERN, message = "用户名需为 4-20 位字母、数字或下划线")
    String username,

    @Schema(description = "密码", example = "12345678")
    @NotBlank(message = "密码不能为空")
    String password
) {
    @Override
    public String toString() {
        return "LoginRequest[redacted]";
    }
}
