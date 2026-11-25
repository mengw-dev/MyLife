package cn.mengw21.mylife.module.auth.controller;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.module.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import cn.mengw21.mylife.module.auth.dto.NicknameRequest;
import cn.mengw21.mylife.module.auth.vo.UserVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "用户认证", description = "注册 / 登录 / 登出 / 当前用户 / 修改密码 / 注销账号")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AccountController {

    private final AuthService authService;

    @Operation(summary = "修改本人昵称")
    @PutMapping("/account/nickname")
    public ApiResponse<UserVO> updateNickname(@Valid @RequestBody NicknameRequest request) {
        return ApiResponse.success("昵称已保存", authService.updateNickname(request.nickname().strip()));
    }

    /** 注销账号（登录后） */
    @Operation(summary = "注销账号", description = "清理当前用户的全部个人数据与媒体文件后删除账号，并使会话失效")
    @DeleteMapping("/account")
    public ApiResponse<Void> deleteAccount(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        authService.deleteAccount(httpRequest, httpResponse);
        return ApiResponse.success("账号已注销", null);
    }
}
