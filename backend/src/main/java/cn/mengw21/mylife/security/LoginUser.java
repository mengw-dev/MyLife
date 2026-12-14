package cn.mengw21.mylife.security;

import lombok.Getter;
import java.io.Serial;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;

/** Spring Security 登录主体，以用户 ID 标识同一账号。 */
@Getter
public class LoginUser implements UserDetails {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long id;

    private final String username;

    /** 老版本已序列化的登录主体反序列化为 0，与迁移初值一致。 */
    private final long sessionVersion;

    /** 供认证使用的 BCrypt 密码哈希。 */
    private final String password;

    private final Collection<? extends GrantedAuthority> authorities;

    public LoginUser(
        Long id,
        String username,
        String password,
        Collection<? extends GrantedAuthority> authorities
    ) {
        this(id, username, password, authorities, 0L);
    }

    public LoginUser(
        Long id,
        String username,
        String password,
        Collection<? extends GrantedAuthority> authorities,
        long sessionVersion
    ) {
        this.id = id;
        this.username = username;
        this.sessionVersion = sessionVersion;
        this.password = password;
        this.authorities = authorities == null ? Collections.emptyList() : authorities;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LoginUser login && id.equals(login.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
