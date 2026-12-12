package campushelp.exception;

public class TicketNotFoundException extends BusinessException {
    public TicketNotFoundException(String message) {
        super(ErrorCode.NOT_FOUND, message);
    }
}
