package campushelp.web;

import campushelp.ticket.TicketService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tickets")
public class TicketController {
    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateTicketResponse create(
            @Valid @RequestBody CreateTicketRequest request,
            HttpSession session) {
        Long currentUserId = (Long) session.getAttribute("userId");

        Long id = ticketService.createTicket(
                request.getTitle(),
                request.getDescription(),
                request.getLocation(),
                currentUserId
        );

        return new CreateTicketResponse(id);
    }

    @GetMapping("/me")
    public TicketPageResponse myTickets(
            HttpSession session,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long currentUserId = (Long) session.getAttribute("userId");
        return ticketService.listForStudent(currentUserId, page, size);
    }

    @GetMapping("/processing/me")
    public TicketPageResponse myProcessing(
            HttpSession session,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long currentUserId = (Long) session.getAttribute("userId");
        return ticketService.listMyProcessing(currentUserId, page, size);
    }

    @GetMapping("/pending")
    public TicketPageResponse pendingTickets(
            HttpSession session,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long currentUserId = (Long) session.getAttribute("userId");
        return ticketService.listPendingForWorker(currentUserId, page, size);
    }

    @PostMapping("/{ticketId}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void accept(
            @PathVariable("ticketId") Long ticketId,
            HttpSession session) {
        Long currentUserId = (Long) session.getAttribute("userId");
        ticketService.acceptTicket(ticketId, currentUserId);
    }

    @PostMapping("/{ticketId}/start")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void startProcessing(
            @PathVariable("ticketId") Long ticketId,
            HttpSession session) {
        Long currentUserId = (Long) session.getAttribute("userId");
        ticketService.startProcessingTicket(ticketId, currentUserId);
    }

    @PostMapping("/{ticketId}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(
            @PathVariable("ticketId") Long ticketId,
            HttpSession session) {
        Long currentUserId = (Long) session.getAttribute("userId");
        ticketService.closeTicket(ticketId, currentUserId);
    }

    @GetMapping("/{ticketId}")
    public TicketDetailResponse detail(
            @PathVariable("ticketId") Long ticketId,
            HttpSession session) {
        Long currentUserId = (Long) session.getAttribute("userId");
        return ticketService.getDetail(ticketId, currentUserId);
    }

    @GetMapping("/{ticketId}/timeline")
    public TicketTimelineResponse timeline(
            @PathVariable("ticketId") Long ticketId,
            HttpSession session) {
        Long currentUserId = (Long) session.getAttribute("userId");
        return ticketService.getTimeline(ticketId, currentUserId);
    }
}
