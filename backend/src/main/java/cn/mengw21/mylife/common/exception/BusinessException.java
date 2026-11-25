package cn.mengw21.mylife.common.exception;

import cn.mengw21.mylife.common.api.ApiResponse;
import lombok.Getter;

/** 业务失败，由全局异常处理器映射为 HTTP 状态和响应体。 */
@Getter
public class BusinessException extends RuntimeException {

    /** 业务错误码（协议见 {@link ApiResponse}） */
    private final int code;

    /**
     * 默认按参数错误（40001）抛出。
     */
    public BusinessException(String message) {
        this(ApiResponse.PARAM_ERROR, message);
    }

    /**
     * @param code    业务错误码
     * @param message 对用户可读的提示信息
     */
    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }
}
