package campushelp;

public class TicketAcceptChecks {

    public static void main(String[] args) {
        expectAccepted("normal-accept", 2001L);
        expectAccepted("smallest-valid-worker-id", 1L);
        expectAccepted("largest-valid-worker-id", Long.MAX_VALUE);

        expectInvalidWorkerId("null-worker-id", null);
        expectInvalidWorkerId("zero-worker-id", 0L);
        expectInvalidWorkerId("negative-worker-id", -1L);

        expectDuplicateRejected("same-worker-cannot-accept-again", 2001L);
        expectDuplicateRejected("another-worker-cannot-replace-owner", 2002L);

        System.out.println("All 8 accept checks passed.");
    }

    private static Ticket createTicket() {
        return new Ticket(null, "宿舍断网", "无法打开网页", "302", 1001L);
    }

    private static void expectAccepted(String caseName, Long workerId) {
        Ticket ticket = createTicket();
        ticket.accept(workerId);

        check(ticket.getStatus() == TicketStatus.ACCEPTED, caseName + ": wrong status");
        check(workerId.equals(ticket.getAssigneeId()), caseName + ": wrong owner");
        System.out.println("PASS " + caseName);
    }

    private static void expectInvalidWorkerId(String caseName, Long workerId) {
        Ticket ticket = createTicket();

        try {
            ticket.accept(workerId);
        } catch (IllegalArgumentException expected) {
            check(ticket.getStatus() == TicketStatus.PENDING, caseName + ": status changed after failure");
            check(ticket.getAssigneeId() == null, caseName + ": owner changed after failure");
            System.out.println("PASS " + caseName);
            return;
        }

        throw new AssertionError(caseName + ": invalid worker ID was accepted");
    }

    private static void expectDuplicateRejected(String caseName, Long secondWorkerId) {
        Ticket ticket = createTicket();
        Long firstWorkerId = 2001L;
        ticket.accept(firstWorkerId);

        try {
            ticket.accept(secondWorkerId);
        } catch (IllegalStateException expected) {
            check(ticket.getStatus() == TicketStatus.ACCEPTED, caseName + ": status changed after failure");
            check(firstWorkerId.equals(ticket.getAssigneeId()), caseName + ": original owner was replaced");
            System.out.println("PASS " + caseName);
            return;
        }

        throw new AssertionError(caseName + ": duplicate acceptance was allowed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
