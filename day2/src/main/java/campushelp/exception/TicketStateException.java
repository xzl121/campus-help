package campushelp.exception;

public class TicketStateException extends BusinessException {
    public TicketStateException(String message) {
        super(ErrorCode.STATE_CONFLICT, message);
    }
}
