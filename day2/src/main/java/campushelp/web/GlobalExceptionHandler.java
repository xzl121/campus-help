package campushelp.web;

import campushelp.exception.TicketForbiddenException;
import campushelp.exception.TicketNotFoundException;
import campushelp.exception.TicketStateException;
import campushelp.exception.UnauthorizedException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleInvalidArgument(IllegalArgumentException exception) {
        return Map.of("message", exception.getMessage() == null ? "参数不合法" : exception.getMessage());
    }

    @ExceptionHandler(UnauthorizedException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Map<String, String> handleUnauthorized(UnauthorizedException exception) {
        return Map.of("message", exception.getMessage());
    }

    @ExceptionHandler(TicketForbiddenException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Map<String, String> handleForbidden(TicketForbiddenException exception) {
        return Map.of("message", exception.getMessage());
    }

    @ExceptionHandler(TicketNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleNotFound(TicketNotFoundException exception) {
        return Map.of("message", exception.getMessage());
    }

    @ExceptionHandler(TicketStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleStateConflict(TicketStateException exception) {
        return Map.of("message", exception.getMessage());
    }
}
