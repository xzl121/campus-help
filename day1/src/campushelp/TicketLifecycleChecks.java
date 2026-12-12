package campushelp;

import java.util.Objects;

public class TicketLifecycleChecks {
    private static int passedCount;

    public static void main(String[] args) {
        passedCount = 0;
        checkFullLifecycle();

        for (Long workerId : new Long[] {null, 0L, -1L}) {
            Ticket closingTicket = processingTicket();
            expectRejected("close-invalid-worker-" + workerId,
                    IllegalArgumentException.class, closingTicket,
                    () -> closingTicket.close(workerId));

            Ticket startingTicket = acceptedTicket();
            expectRejected("start-invalid-worker-" + workerId,
                    IllegalArgumentException.class, startingTicket,
                    () -> startingTicket.startProcessing(workerId));
        }

        Ticket pending = newTicket();
        expectRejected("pending-ticket-cannot-close", IllegalStateException.class,
                pending, () -> pending.close(2001L));

        Ticket accepted = acceptedTicket();
        expectRejected("accepted-ticket-cannot-close", IllegalStateException.class,
                accepted, () -> accepted.close(2001L));

        Ticket processing = processingTicket();
        expectRejected("other-worker-cannot-close", IllegalStateException.class,
                processing, () -> processing.close(2002L));

        Ticket closed = processingTicket();
        closed.close(2001L);
        expectRejected("closed-ticket-cannot-close-again", IllegalStateException.class,
                closed, () -> closed.close(2001L));

        Ticket notAccepted = newTicket();
        expectRejected("pending-ticket-cannot-start", IllegalStateException.class,
                notAccepted, () -> notAccepted.startProcessing(2001L));

        Ticket alreadyProcessing = processingTicket();
        expectRejected("processing-ticket-cannot-start-again", IllegalStateException.class,
                alreadyProcessing, () -> alreadyProcessing.startProcessing(2001L));

        System.out.println("All " + passedCount + " lifecycle checks passed.");
    }

    private static Ticket newTicket() {
        return new Ticket(null, "宿舍断网", "无法打开网页", "302", 1001L);
    }

    private static Ticket acceptedTicket() {
        Ticket ticket = newTicket();
        ticket.accept(2001L);
        return ticket;
    }

    private static Ticket processingTicket() {
        Ticket ticket = acceptedTicket();
        ticket.startProcessing(2001L);
        return ticket;
    }

    private static void checkFullLifecycle() {
        Ticket ticket = newTicket();
        check(ticket.getStatus() == TicketStatus.PENDING, "new ticket must be pending");

        ticket.accept(2001L);
        check(ticket.getStatus() == TicketStatus.ACCEPTED, "accept must change status");
        check(Long.valueOf(2001L).equals(ticket.getAssigneeId()), "accept must set the owner");

        ticket.startProcessing(2001L);
        check(ticket.getStatus() == TicketStatus.PROCESSING, "start must change status");

        ticket.close(2001L);
        check(ticket.getStatus() == TicketStatus.CLOSED, "close must change status");
        check(Long.valueOf(2001L).equals(ticket.getAssigneeId()), "close must preserve the owner");
        pass("full-lifecycle");
    }

    private static void expectRejected(String caseName,
                                       Class<? extends RuntimeException> exceptionType,
                                       Ticket ticket, Runnable operation) {
        TicketStatus originalStatus = ticket.getStatus();
        Long originalOwner = ticket.getAssigneeId();

        try {
            operation.run();
        } catch (RuntimeException actual) {
            if (!exceptionType.isInstance(actual)) {
                throw new AssertionError(caseName + ": wrong exception type", actual);
            }
            check(ticket.getStatus() == originalStatus, caseName + ": status changed after failure");
            check(Objects.equals(originalOwner, ticket.getAssigneeId()), caseName + ": owner changed after failure");
            pass(caseName);
            return;
        }

        throw new AssertionError(caseName + ": forbidden operation succeeded");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void pass(String caseName) {
        passedCount++;
        System.out.println("PASS " + caseName);
    }
}
