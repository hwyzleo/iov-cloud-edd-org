package net.hwyz.iov.cloud.edd.org.service.domain.exception;

import net.hwyz.iov.cloud.framework.common.exception.CommonErrorCode;

/**
 * 组织服务业务异常（统一携带参数校验错误码，供全局异常处理器输出可理解提示）
 */
public class BusinessException extends net.hwyz.iov.cloud.framework.common.exception.BusinessException {

    public BusinessException(String message) {
        super(CommonErrorCode.INVALID_PARAM, message);
    }

    public BusinessException(String message, Throwable cause) {
        super(CommonErrorCode.INVALID_PARAM, message);
        if (cause != null) {
            initCause(cause);
        }
    }
}
