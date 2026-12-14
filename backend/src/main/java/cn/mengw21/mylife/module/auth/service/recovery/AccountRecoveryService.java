package cn.mengw21.mylife.module.auth.service.recovery;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.dto.ResetPasswordRequest;
import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.AccountRecoveryCodeMapper;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.AccountWriteLock;
import cn.mengw21.mylife.module.auth.service.BcryptPasswordPolicy;
import cn.mengw21.mylife.module.auth.service.LoginSessionService;
import cn.mengw21.mylife.security.CurrentUser;
import cn.mengw21.mylife.security.LoginAttemptLimiter;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class AccountRecoveryService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserMapper users;
    private final AccountRecoveryCodeMapper recoveryCodes;
    private final AccountWriteLock accountWriteLock;
    private final LoginSessionService sessions;
    private final PasswordEncoder passwords;
    private final LoginAttemptLimiter loginAttempts;

    @Transactional
    public String issueRecoveryCode(String password) {
        if (CurrentUser.getTrialTemplateUserId() != null) {
            throw new BusinessException(ApiResponse.FORBIDDEN, "体验账号不能生成恢复码");
        }
        long userId = accountWriteLock.lockCurrentUser();
        User user = users.selectById(userId);
        if (!canRecover(user) || BcryptPasswordPolicy.exceedsMaximumBytes(password)
            || !passwords.matches(password, user.getPasswordHash())) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "无法生成恢复码，请核对当前密码");
        }

        byte[] randomBytes = new byte[32];
        RANDOM.nextBytes(randomBytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        recoveryCodes.replaceCodeHash(userId, hashCode(code));
        return code;
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        BcryptPasswordPolicy.requireSupportedByteLength(request.newPassword());
        User match = users.selectOne(Wrappers.<User>lambdaQuery()
            .select(User::getId)
            .eq(User::getUsername, request.username()));
        if (match == null || users.selectUserIdForUpdate(match.getId()) == null) {
            throw invalidCode();
        }
        long userId = match.getId();
        // 锁定读刷新事务快照，避免并发请求复用刚被消费或替换的恢复码。
        User user = users.selectOne(Wrappers.<User>lambdaQuery().eq(User::getId, userId).last("FOR UPDATE"));
        String stored = recoveryCodes.lockCodeHashHex(userId);
        if (!canRecover(user) || stored == null
            || !MessageDigest.isEqual(HexFormat.of().parseHex(stored), hashCode(request.recoveryCode()))) {
            throw invalidCode();
        }

        users.update(
            new User(),
            Wrappers.<User>lambdaUpdate()
                .eq(User::getId, userId)
                .set(User::getPasswordHash, passwords.encode(request.newPassword()))
                .setIncrBy(User::getSessionVersion, 1)
        );
        recoveryCodes.deleteCode(userId);
        sessions.expireAccountSessionsAfterCommit(userId);
        String username = user.getUsername();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                loginAttempts.resetAfterSuccess(username);
            }
        });
    }

    private static boolean canRecover(User user) {
        return user != null && Integer.valueOf(User.STATUS_ACTIVE).equals(user.getStatus())
            && user.getTrialTemplateUserId() == null && user.getTrialTemplateKey() == null;
    }

    private static byte[] hashCode(String code) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("运行环境缺少 SHA-256", exception);
        }
    }

    private static BusinessException invalidCode() {
        return new BusinessException(ApiResponse.PARAM_ERROR, "用户名或恢复码无效");
    }
}
