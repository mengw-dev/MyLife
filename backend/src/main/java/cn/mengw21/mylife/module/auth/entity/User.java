package cn.mengw21.mylife.module.auth.entity;

import cn.mengw21.mylife.common.entity.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_user")
public class User extends BaseEntity {

    /** 正常状态 */
    public static final int STATUS_ACTIVE = 1;

    /** 注销 / 停用状态 */
    public static final int STATUS_DISABLED = 0;

    /** 登录名，唯一 */
    private String username;

    /** BCrypt 密文，任何接口都不允许返回 */
    @ToString.Exclude
    private String passwordHash;

    /** 凭据变更与版本递增在同一事务中提交。 */
    private Long sessionVersion;

    private String nickname;

    /** 旧数据兼容字段，新账号不再采集。 */
    @ToString.Exclude
    private String email;

    /** 用户状态：1 正常 / 0 注销或停用 */
    private Integer status;

    /** 最后登录时间（UTC） */
    private LocalDateTime lastLoginAt;

    /** 内置体验模板的稳定标识，仅模板账号有值。 */
    private String trialTemplateKey;

    /** 本次体验使用的模板账号 ID，普通账号为空。 */
    private Long trialTemplateUserId;

    /** 本次体验的到期时间（UTC），普通账号为空。 */
    private LocalDateTime trialExpiresAt;
}
