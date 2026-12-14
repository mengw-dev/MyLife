package cn.mengw21.mylife.module.auth.service.account;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.dto.ChangePasswordRequest;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.AccountRecoveryCodeMapper;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.auth.service.BcryptPasswordPolicy;
import cn.mengw21.mylife.module.auth.service.LoginSessionService;
import cn.mengw21.mylife.module.auth.vo.UserVO;
import cn.mengw21.mylife.security.CurrentUser;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final UserMapper userMapper;
    private final AccountRecoveryCodeMapper recoveryCodes;
    private final AccountWriteLock accountWriteLock;
    private final PasswordEncoder passwordEncoder;
    private final UserCleanupService userCleanupService;
    private final LoginSessionService loginSessionService;

    @Transactional
    public UserVO updateNickname(String nickname) {
        long userId = CurrentUser.requireUserId();
        userMapper.update(
            new User(),
            Wrappers.<User>lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getNickname, nickname)
        );
        return UserVO.from(requireUserById(userId));
    }

    @Transactional
    public void changePassword(
        ChangePasswordRequest request,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        BcryptPasswordPolicy.requireSupportedByteLength(request.newPassword());
        long userId = accountWriteLock.lockCurrentUser();
        User user = requireUserById(userId);
        if (BcryptPasswordPolicy.exceedsMaximumBytes(request.oldPassword())
            || !passwordEncoder.matches(request.oldPassword(), user.getPasswordHash())) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "原密码错误");
        }

        userMapper.update(
            new User(),
            Wrappers.<User>lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getPasswordHash, passwordEncoder.encode(request.newPassword()))
                .setIncrBy(User::getSessionVersion, 1)
        );
        recoveryCodes.deleteCode(userId);

        loginSessionService.endLoginSessionAfterCommit(httpRequest, httpResponse);
    }

    @Transactional
    public void deleteAccount(
        String password,
        HttpServletRequest httpRequest,
        HttpServletResponse httpResponse
    ) {
        long userId = accountWriteLock.lockCurrentUser();
        User user = requireUserById(userId);
        if (user.getTrialTemplateUserId() != null || user.getTrialTemplateKey() != null) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验账号和模板账号不能自行注销");
        }
        if (BcryptPasswordPolicy.exceedsMaximumBytes(password)
            || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "当前密码错误");
        }

        // 先按外键依赖删除业务数据，照片文件在提交之后清理
        userCleanupService.deleteUserOwnedData(userId);

        userMapper.deleteById(userId);
        loginSessionService.endLoginSessionAfterCommit(httpRequest, httpResponse);
    }

    /** 已登录账号查不到时，按无效登录处理。 */
    public User requireUserById(long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "用户不存在，请重新登录");
        }
        return user;
    }
}
