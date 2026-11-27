package cn.mengw21.mylife.module.auth.service;

import cn.mengw21.mylife.module.auth.dto.ChangePasswordRequest;
import cn.mengw21.mylife.module.auth.dto.LoginRequest;
import cn.mengw21.mylife.module.auth.dto.RegisterRequest;
import cn.mengw21.mylife.module.auth.vo.UserVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 认证状态取自服务端会话。 */
public interface AuthService {

    boolean isRegistrationEnabled();

    UserVO register(RegisterRequest request);

    /**
     * 登录：校验用户并把认证信息写入 Session；成功后刷新 last_login_at
     *
     * @param request  登录请求
     * @param httpRequest  HTTP 请求（用于写 Session）
     * @param httpResponse HTTP 响应
     * @return 登录用户信息
     */
    UserVO login(LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse);

    /**
     * 登出：清理 SecurityContext 并使 Session 失效
     */
    void logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse);

    /**
     * 获取当前登录用户信息
     */
    UserVO getCurrentUser();

    UserVO updateNickname(String nickname);

    /**
     * 修改密码并在事务提交后退出当前会话。
     */
    void changePassword(ChangePasswordRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse);

    /**
     * 注销账号和关联数据，提交后清理文件并退出当前会话。
     */
    void deleteAccount(HttpServletRequest httpRequest, HttpServletResponse httpResponse);
}
