package campushelp.exception;

import org.springframework.http.HttpStatus;

/**
 * 业务错误码。HTTP 状态码与默认文案集中在枚举里，
 * 客户端可按 code 判断，不必依赖中文文案。
 */
public enum ErrorCode {
    INVALID_PARAMETER(HttpStatus.BAD_REQUEST, "参数不合法"),
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "请求参数校验失败"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "请先登录"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "无权操作"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "资源不存在"),
    STATE_CONFLICT(HttpStatus.CONFLICT, "状态冲突"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部错误");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
