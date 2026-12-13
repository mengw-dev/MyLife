package cn.mengw21.mylife.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record IssueRecoveryCodeRequest(
    @NotBlank @Size(max = 64) String password
) {
    @Override
    public String toString() {
        return "IssueRecoveryCodeRequest[redacted]";
    }
}
