package campushelp.web;

import java.time.LocalDateTime;

public record TicketDetailResponse(
        Long id,
        String title,
        String description,
        String location,
        String status,
        Long assigneeId,
        LocalDateTime createdAt
) {
}
