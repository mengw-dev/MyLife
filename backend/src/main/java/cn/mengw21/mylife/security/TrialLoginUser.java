package cn.mengw21.mylife.security;

import lombok.Getter;

import java.io.Serial;
import java.util.List;

/** 体验登录由服务端分配账号，主体只携带体验身份和模板归属。 */
@Getter
public final class TrialLoginUser extends LoginUser {

    @Serial
    private static final long serialVersionUID = 1L;

    private final long templateUserId;

    public TrialLoginUser(Long id, String username, long templateUserId) {
        super(id, username, null, List.of());
        this.templateUserId = templateUserId;
    }
}
