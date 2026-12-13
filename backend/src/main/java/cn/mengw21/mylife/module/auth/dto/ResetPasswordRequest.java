package cn.mengw21.mylife.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
    @NotBlank @Pattern(regexp = RegisterRequest.USERNAME_PATTERN) String username,
    @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String recoveryCode,
    @NotBlank @Size(min = 8, max = 64) String newPassword
) {
    @Override
    public String toString() {
        return "ResetPasswordRequest[redacted]";
    }
}
