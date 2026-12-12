package campushelp.persistence;

import campushelp.ticket.TicketAction;

import java.time.LocalDateTime;

public class TicketLogRow {
    private Long id;
    private Long ticketId;
    private Long operatorId;
    private TicketAction action;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public Long getOperatorId() { return operatorId; }
    public void setOperatorId(Long operatorId) { this.operatorId = operatorId; }

    public TicketAction getAction() { return action; }
    public void setAction(TicketAction action) { this.action = action; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
