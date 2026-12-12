package campushelp.persistence;

import campushelp.ticket.TicketAction;
import campushelp.ticket.TicketStatus;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("mysql")
@EnabledIfSystemProperty(named = "learning.mysql.checks", matches = "true")
class TicketLogMapperTest {
    @Autowired private TicketLogMapper logMapper;
    @Autowired private TicketMapper ticketMapper;
    @Autowired private JdbcTemplate jdbc;

    @BeforeEach
    void requireTransactionalTables() {
        for (String table : new String[] {"ticket", "ticket_log"}) {
            assertEquals("InnoDB", jdbc.queryForObject("""
                SELECT ENGINE FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
                """, String.class, table));
        }
    }

    @Test
    @Transactional
    void insertShouldMapEveryLogFieldAndFillItsGeneratedId() {
        TicketRow ticket = new TicketRow();
        ticket.setTitle("日志参数绑定验收");
        ticket.setDescription("可回滚的学习测试");
        ticket.setLocation("302");
        ticket.setStudentId(1001L);
        ticket.setStatus(TicketStatus.ACCEPTED);
        ticket.setAssigneeId(2001L);
        ticket.setCreatedAt(LocalDateTime.now().withNano(123456000));
        assertEquals(1, ticketMapper.insert(ticket));

        TicketLogRow log = new TicketLogRow();
        log.setTicketId(ticket.getId());
        log.setOperatorId(2001L);
        log.setAction(TicketAction.ACCEPT);
        log.setCreatedAt(LocalDateTime.now().withNano(123456000));
        assertEquals(1, logMapper.insert(log));
        assertNotNull(log.getId());
        assertTrue(log.getId() > 0);

        var stored = jdbc.queryForMap("""
            SELECT ticket_id, operator_id, action
            FROM ticket_log WHERE id = ?
            """, log.getId());
        assertEquals(ticket.getId().longValue(), ((Number) stored.get("ticket_id")).longValue());
        assertEquals(2001L, ((Number) stored.get("operator_id")).longValue());
        assertEquals("ACCEPT", stored.get("action"));
        java.sql.Timestamp storedTime = jdbc.queryForObject(
                "SELECT created_at FROM ticket_log WHERE id = ?",
                java.sql.Timestamp.class, log.getId());
        assertNotNull(storedTime);
        assertEquals(log.getCreatedAt(), storedTime.toLocalDateTime());
    }
}
