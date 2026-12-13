package cn.mengw21.mylife.module.auth.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.module.auth.dto.IssueRecoveryCodeRequest;
import cn.mengw21.mylife.module.auth.dto.ResetPasswordRequest;
import cn.mengw21.mylife.module.auth.service.recovery.AccountRecoveryService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AccountRecoveryController {

    private final AccountRecoveryService recovery;

    @PostMapping("/account/recovery-code")
    public ResponseEntity<ApiResponse<Map<String, String>>> issueRecoveryCode(
        @Valid @RequestBody IssueRecoveryCodeRequest request
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(ApiResponse.success(Map.of("recoveryCode", recovery.issueRecoveryCode(request.password()))));
    }

    @SecurityRequirements
    @PostMapping("/auth/password/reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        recovery.resetPassword(request);
        return ApiResponse.success("密码已重设，请重新登录", null);
    }
}
