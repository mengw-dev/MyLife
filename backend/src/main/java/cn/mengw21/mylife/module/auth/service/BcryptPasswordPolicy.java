package cn.mengw21.mylife.module.auth.service;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;

import java.nio.charset.StandardCharsets;

/** BCrypt 按 UTF-8 编码后的字节数限制密码长度。 */
public final class BcryptPasswordPolicy {

    private static final int MAX_PASSWORD_BYTES = 72;

    private BcryptPasswordPolicy() {
    }

    public static boolean exceedsMaximumBytes(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    public static void requireSupportedByteLength(String password) {
        if (exceedsMaximumBytes(password)) {
            throw new BusinessException(ApiResponse.PARAM_ERROR, "密码的 UTF-8 编码长度不能超过 72 字节");
        }
    }
}
