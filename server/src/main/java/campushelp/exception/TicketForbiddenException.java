package campushelp.exception;

public class TicketForbiddenException extends BusinessException {
    public TicketForbiddenException(String message) {
        super(ErrorCode.FORBIDDEN, message);
    }
}
