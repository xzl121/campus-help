package campushelp.learning;

import java.time.LocalDateTime;

import campushelp.persistence.TicketMapper;
import campushelp.persistence.TicketRow;
import campushelp.ticket.TicketStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("mysql")
@ConditionalOnProperty(name = "learning.persistence.action")
public class TicketPersistenceDemo implements ApplicationRunner {

    private final TicketMapper mapper;
    private final String action;
    private final long ticketId;

    public TicketPersistenceDemo(TicketMapper mapper,
                                 @Value("${learning.persistence.action}") String action,
                                 @Value("${learning.persistence.id:0}") long ticketId) {
        this.mapper = mapper;
        this.action = action;
        this.ticketId = ticketId;
    }

    // Spring invokes this runner through its transaction proxy.
    // The create transaction commits when this method returns successfully.
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        System.out.println("PERSISTENCE_PROCESS_ID=" + ProcessHandle.current().pid());

        if ("create".equals(action)) {
            TicketRow ticket = new TicketRow();
            ticket.setTitle("第二天重启持久化验收");
            ticket.setDescription("提交后由另一个 Java 进程查询的学习样例");
            ticket.setLocation("学习环境302");
            ticket.setStudentId(1001L);
            ticket.setStatus(TicketStatus.PENDING);
            ticket.setAssigneeId(null);
            ticket.setCreatedAt(LocalDateTime.now().withNano(0));

            int rows = mapper.insert(ticket);
            if (rows != 1 || ticket.getId() == null) {
                throw new IllegalStateException("Sample ticket insertion failed");
            }
            System.out.println("INSERTED_TICKET_ID=" + ticket.getId());
        } else if ("read".equals(action)) {
            if (ticketId <= 0) {
                throw new IllegalArgumentException("A positive sample ticket ID is required");
            }
            TicketRow ticket = mapper.findById(ticketId);
            if (ticket == null) {
                throw new IllegalStateException("Sample ticket was not found after restart");
            }
            if (!"第二天重启持久化验收".equals(ticket.getTitle())
                    || !"提交后由另一个 Java 进程查询的学习样例".equals(ticket.getDescription())
                    || !"学习环境302".equals(ticket.getLocation())
                    || !Long.valueOf(1001L).equals(ticket.getStudentId())
                    || ticket.getStatus() != TicketStatus.PENDING
                    || ticket.getAssigneeId() != null
                    || ticket.getCreatedAt() == null) {
                throw new IllegalStateException("The sample ticket fields did not match the expectation");
            }
            System.out.println("LOADED_TICKET_ID=" + ticket.getId());
            System.out.println("LOADED_TITLE=" + ticket.getTitle());
            System.out.println("LOADED_STATUS=" + ticket.getStatus());
            System.out.println("PERSISTENCE_READ=PASSED");
        } else {
            throw new IllegalArgumentException("Persistence action must be create or read");
        }
    }
}
