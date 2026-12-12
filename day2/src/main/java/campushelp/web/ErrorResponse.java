package campushelp.web;

import java.time.LocalDateTime;

/**
 * 统一错误响应。成功响应仍返回业务对象本身，不使用包裹结构。
 */
public record ErrorResponse(
        String code,
        String message,
        String path,
        LocalDateTime timestamp
) {
}
