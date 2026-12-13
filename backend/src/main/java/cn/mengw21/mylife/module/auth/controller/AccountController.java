package cn.mengw21.mylife.module.auth.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.module.auth.dto.ChangePasswordRequest;
import cn.mengw21.mylife.module.auth.dto.DeleteAccountRequest;
import cn.mengw21.mylife.module.auth.dto.NicknameRequest;
import cn.mengw21.mylife.module.auth.service.account.AccountService;
import cn.mengw21.mylife.module.auth.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "账号管理", description = "修改昵称、修改密码和注销账号")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @Operation(summary = "修改本人昵称")
    @PutMapping("/account/nickname")
    public ApiResponse<UserVO> updateNickname(@Valid @RequestBody NicknameRequest request) {
        return ApiResponse.success("昵称已保存", accountService.updateNickname(request.nickname().strip()));
    }

    /** 修改密码（成功后需重新登录） */
    @Operation(summary = "修改密码", description = "校验原密码后更新，成功即注销当前会话要求重新登录")
    @PutMapping("/auth/password")
    public ApiResponse<Void> changePassword(
        @Valid @RequestBody ChangePasswordRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        accountService.changePassword(request, httpRequest, httpResponse);
        return ApiResponse.success("密码修改成功，请重新登录", null);
    }

    /** 注销账号（登录后） */
    @Operation(summary = "注销账号", description = "校验当前密码后清理当前用户的全部个人数据与媒体文件后删除账号，并使会话失效")
    @DeleteMapping("/account")
    public ApiResponse<Void> deleteAccount(
        @Valid @RequestBody DeleteAccountRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        accountService.deleteAccount(request.password(), httpRequest, httpResponse);
        return ApiResponse.success("账号已注销", null);
    }
}
