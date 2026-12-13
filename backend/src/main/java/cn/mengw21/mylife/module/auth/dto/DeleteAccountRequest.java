package cn.mengw21.mylife.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeleteAccountRequest(
    @NotBlank(message = "请填写当前密码") @Size(max = 64) String password
) {
    @Override
    public String toString() {
        return "DeleteAccountRequest[redacted]";
    }
}
