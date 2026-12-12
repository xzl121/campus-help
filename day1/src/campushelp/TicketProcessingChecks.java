package campushelp;

public class TicketProcessingChecks {

    public static void main(String[] args) {
        boolean ownerPassed = ownerCanStart();
        boolean otherWorkerPassed = otherWorkerIsRejected();

        if (!ownerPassed || !otherWorkerPassed) {
            throw new AssertionError("Processing permission checks failed. Fix the owner condition in Ticket.startProcessing.");
        }

        System.out.println("All 2 processing permission checks passed.");
    }

    private static Ticket createAcceptedTicket() {
        Ticket ticket = new Ticket(null, "宿舍断网", "无法打开网页", "302", 1001L);
        ticket.accept(2001L);
        return ticket;
    }

    private static boolean ownerCanStart() {
        Ticket ticket = createAcceptedTicket();

        try {
            ticket.startProcessing(2001L);
        } catch (IllegalStateException unexpected) {
            System.out.println("FAIL owner-can-start: owner 2001 was rejected");
            return false;
        }

        boolean passed = ticket.getStatus() == TicketStatus.PROCESSING
                && Long.valueOf(2001L).equals(ticket.getAssigneeId());
        System.out.println(passed
                ? "PASS owner-can-start"
                : "FAIL owner-can-start: wrong state or owner");
        return passed;
    }

    private static boolean otherWorkerIsRejected() {
        Ticket ticket = createAcceptedTicket();

        try {
            ticket.startProcessing(2002L);
        } catch (IllegalStateException expected) {
            boolean passed = ticket.getStatus() == TicketStatus.ACCEPTED
                    && Long.valueOf(2001L).equals(ticket.getAssigneeId());
            System.out.println(passed
                    ? "PASS other-worker-is-rejected"
                    : "FAIL other-worker-is-rejected: state or owner changed after failure");
            return passed;
        }

        System.out.println("FAIL other-worker-is-rejected: worker 2002 was allowed to start");
        return false;
    }
}
