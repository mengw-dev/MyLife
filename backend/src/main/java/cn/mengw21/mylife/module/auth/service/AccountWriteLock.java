package cn.mengw21.mylife.module.auth.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.module.auth.mapper.UserMapper;
import cn.mengw21.mylife.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class AccountWriteLock {

    private final UserMapper userMapper;

    /** 在读取或锁定关联记录前取得账号行锁，与注销保持同一顺序。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public long lockCurrentUser() {
        long userId = CurrentUser.requireUserId();
        if (userMapper.selectUserIdForUpdate(userId) == null) {
            throw new BusinessException(ApiResponse.UNAUTHORIZED, "账号已失效，请重新登录");
        }
        return userId;
    }
}
