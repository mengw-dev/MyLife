package cn.mengw21.mylife.module.trial.service;

import cn.mengw21.mylife.module.auth.entity.User;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.module.auth.service.account.UserCleanupService;
import cn.mengw21.mylife.module.trial.config.TrialProperties;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TrialLifecycleService {

    private final TrialProperties properties;
    private final UserMapper userMapper;
    private final TrialTemplateService templates;
    private final UserCleanupService userCleanupService;

    @Transactional
    public boolean validateTrialSession(long userId, long templateUserId, boolean renew) {
        if (!properties.enabled()) {
            return false;
        }

        User user = renew ? lockTrialUser(userId) : userMapper.selectById(userId);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (user == null
            || !Long.valueOf(templateUserId).equals(user.getTrialTemplateUserId())
            || !Integer.valueOf(User.STATUS_ACTIVE).equals(user.getStatus())
            || !user.getTrialExpiresAt().isAfter(now)
            || !templates.isAvailableTemplateUser(templateUserId)) {
            return false;
        }

        if (renew) {
            userMapper.update(
                null,
                Wrappers.<User>lambdaUpdate()
                    .eq(User::getId, userId)
                    .set(User::getTrialExpiresAt, now.plus(properties.idleTimeout()))
            );
        }
        return true;
    }

    @Transactional
    public void endTrial(long userId) {
        User user = lockTrialUser(userId);
        if (user != null) {
            deleteTrialUser(userId);
        }
    }

    public record ExpiredTrial(
        LocalDateTime expiresAt,
        long userId
    ) {
    }

    public List<ExpiredTrial> findExpiredTrials(LocalDateTime cutoff, ExpiredTrial after, int limit) {
        var query = Wrappers.<User>lambdaQuery()
            .select(User::getId, User::getTrialExpiresAt)
            .le(User::getTrialExpiresAt, cutoff)
            .isNotNull(User::getTrialTemplateUserId);
        if (after != null) {
            query.and(next -> next.gt(User::getTrialExpiresAt, after.expiresAt())
                .or(same -> same.eq(User::getTrialExpiresAt, after.expiresAt())
                    .gt(User::getId, after.userId())));
        }
        query.orderByAsc(User::getTrialExpiresAt).orderByAsc(User::getId);
        return userMapper.selectPage(new Page<>(1, limit, false), query)
            .getRecords().stream()
            .map(user -> new ExpiredTrial(user.getTrialExpiresAt(), user.getId()))
            .toList();
    }

    @Transactional
    public void deleteExpiredTrial(long userId, LocalDateTime cutoff) {
        User user = lockTrialUser(userId);
        // 取得账号行锁后再次确认，避免定时任务删掉已续期的体验。
        if (user != null && !user.getTrialExpiresAt().isAfter(cutoff)) {
            deleteTrialUser(userId);
        }
    }

    private User lockTrialUser(long userId) {
        if (userMapper.selectUserIdForUpdate(userId) == null) {
            return null;
        }
        User user = userMapper.selectById(userId);
        return user.getTrialTemplateUserId() == null ? null : user;
    }

    private void deleteTrialUser(long userId) {
        userCleanupService.deleteUserOwnedData(userId);
        userMapper.deleteById(userId);
    }
}
