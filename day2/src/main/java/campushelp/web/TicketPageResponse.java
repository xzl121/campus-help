package campushelp.web;

import java.util.List;

public record TicketPageResponse(
        long total,
        int page,
        int size,
        List<TicketDetailResponse> items
) {
}
