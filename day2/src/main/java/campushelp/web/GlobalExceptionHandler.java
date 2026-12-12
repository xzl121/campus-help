package campushelp.web;

import campushelp.exception.BusinessException;
import campushelp.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException exception,
                                                        HttpServletRequest request) {
        ErrorCode code = exception.getErrorCode();
        logger.warn("业务异常: code={}, path={}, message={}",
                code.name(), request.getRequestURI(), exception.getMessage());
        return build(code, exception.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException exception,
                                                          HttpServletRequest request) {
        String detail = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        logger.warn("参数校验失败: path={}, detail={}", request.getRequestURI(), detail);
        return build(ErrorCode.VALIDATION_FAILED, detail, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException exception,
                                                            HttpServletRequest request) {
        return build(ErrorCode.INVALID_PARAMETER,
                "参数 " + exception.getName() + " 类型不正确", request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException exception,
                                                              HttpServletRequest request) {
        return build(ErrorCode.INVALID_PARAMETER, "请求体格式不正确", request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleInvalidArgument(IllegalArgumentException exception,
                                                               HttpServletRequest request) {
        return build(ErrorCode.INVALID_PARAMETER, exception.getMessage(), request);
    }

    /**
     * 兜底：未预期异常只返回错误码与固定文案，堆栈仅进服务端日志，不外泄给客户端。
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception exception,
                                                          HttpServletRequest request) {
        logger.error("未处理异常: path={}, type={}",
                request.getRequestURI(), exception.getClass().getName(), exception);
        return build(ErrorCode.INTERNAL_ERROR, null, request);
    }

    private ResponseEntity<ErrorResponse> build(ErrorCode code, String message,
                                                HttpServletRequest request) {
        String resolved = (message == null || message.isBlank())
                ? code.defaultMessage()
                : message;
        return ResponseEntity.status(code.status()).body(new ErrorResponse(
                code.name(), resolved, request.getRequestURI(), LocalDateTime.now()));
    }
}
