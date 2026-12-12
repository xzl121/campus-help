package campushelp;

public class TicketCreationChecks {

    public static void main(String[] args) {
        expectRejected("null-title", null);
        expectRejected("empty-title", "");
        expectRejected("blank-title", "   ");
        expectRejected("51-character-title", "a".repeat(51));

        String boundaryTitle = "a".repeat(50);
        Ticket boundaryTicket = createTicket(boundaryTitle);
        check("50-character-title", boundaryTitle.equals(boundaryTicket.getTitle()));

        Ticket normalTicket = createTicket("  宿舍断网  ");
        check("trim-title", "宿舍断网".equals(normalTicket.getTitle()));
        check("initial-status", normalTicket.getStatus() == TicketStatus.PENDING);
        check("initial-owner", normalTicket.getAssigneeId() == null);
        check("creation-time", normalTicket.getCreatedAt() != null);

        System.out.println("All 9 creation checks passed.");
    }

    private static Ticket createTicket(String title) {
        return new Ticket(null, title, "无法打开网页", "302", 1001L);
    }

    private static void expectRejected(String caseName, String title) {
        try {
            createTicket(title);
        } catch (IllegalArgumentException expected) {
            System.out.println("PASS " + caseName);
            return;
        }

        throw new AssertionError(caseName + ": expected IllegalArgumentException, but creation succeeded");
    }

    private static void check(String caseName, boolean condition) {
        if (!condition) {
            throw new AssertionError(caseName + ": result did not match the expectation");
        }
        System.out.println("PASS " + caseName);
    }
}
