package campushelp.ticket;

import campushelp.exception.TicketNotFoundException;
import campushelp.persistence.TicketMapper;
import campushelp.persistence.TicketRow;
import campushelp.web.TicketDetailResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 MySQL 验证：日志顺序、操作人账号翻译、参与者可见、待接单 FIFO 分页。
 * 测试事务结束时回滚，不污染学习数据。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("mysql")
@EnabledIfSystemProperty(named = "learning.mysql.checks", matches = "true")
@Transactional
class TicketTimelineTest {
    @Autowired private TicketService service;
    @Autowired private TicketMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void timelineShouldReturnThreeLogsInChronologicalOrderWithOperatorAccounts() {
        Long studentId = createUser("STUDENT");
        Long workerId = createUser("WORKER");
        Long ticketId = insertTicket(studentId, LocalDateTime.of(2026, 2, 1, 9, 0));

        service.acceptTicket(ticketId, workerId);
        service.startProcessingTicket(ticketId, workerId);
        service.closeTicket(ticketId, workerId);

        var timeline = service.getTimeline(ticketId, studentId);
        String workerAccount = accountOf(workerId);

        assertEquals("CLOSED", timeline.ticket().status());
        assertEquals(workerId, timeline.ticket().assigneeId());
        assertEquals(List.of("ACCEPT", "START", "CLOSE"),
                timeline.logs().stream().map(item -> item.action()).toList());
        assertTrue(timeline.logs().stream()
                .allMatch(item -> workerId.equals(item.operatorId())));
        assertTrue(timeline.logs().stream()
                .allMatch(item -> workerAccount.equals(item.operatorAccount())));
        assertFalse(timeline.logs().get(0).createdAt()
                .isAfter(timeline.logs().get(2).createdAt()));
    }

    @Test
    void anotherStudentShouldGetNotFoundForTheTimeline() {
        Long studentId = createUser("STUDENT");
        Long strangerId = createUser("STUDENT");
        Long workerId = createUser("WORKER");
        Long ticketId = insertTicket(studentId, LocalDateTime.of(2026, 2, 1, 9, 0));
        service.acceptTicket(ticketId, workerId);

        // 无权访问与不存在返回同一结果，避免枚举
        assertThrows(TicketNotFoundException.class,
                () -> service.getTimeline(ticketId, strangerId));
        assertThrows(TicketNotFoundException.class,
                () -> service.getTimeline(ticketId + 999_999L, strangerId));
    }

    @Test
    void aWorkerShouldReadTheTimelineOfAPendingTicketBeforeAcceptingIt() {
        Long studentId = createUser("STUDENT");
        Long workerId = createUser("WORKER");
        Long ticketId = insertTicket(studentId, LocalDateTime.of(2026, 2, 1, 9, 0));

        var timeline = service.getTimeline(ticketId, workerId);

        assertEquals("PENDING", timeline.ticket().status());
        assertTrue(timeline.logs().isEmpty());
    }

    @Test
    void pendingPageShouldBeFifoAndExcludeClaimedTickets() {
        Long studentId = createUser("STUDENT");
        Long workerId = createUser("WORKER");
        long before = mapper.countPending();

        LocalDateTime early = LocalDateTime.of(1900, 1, 1, 0, 0);
        Long first = insertTicket(studentId, early);
        Long second = insertTicket(studentId, early.plusHours(1));
        Long third = insertTicket(studentId, early.plusHours(2));
        Long claimed = insertTicket(studentId, early.plusHours(3));
        assertEquals(1, mapper.acceptIfPending(claimed, workerId));

        assertEquals(before + 3, mapper.countPending());

        var page = service.listPendingForWorker(workerId, 1, 3);
        assertEquals(before + 3, page.total());
        assertEquals(List.of(first, second, third),
                page.items().stream().map(TicketDetailResponse::id).toList());

        var beyond = service.listPendingForWorker(workerId, 2, 3);
        assertEquals(before + 3, beyond.total());
        assertTrue(beyond.items().stream()
                .noneMatch(item -> List.of(first, second, third).contains(item.id())));
    }

    private String accountOf(Long userId) {
        return jdbc.queryForObject("SELECT account FROM app_user WHERE id = ?",
                String.class, userId);
    }

    private Long createUser(String role) {
        return new SimpleJdbcInsert(jdbc).withTableName("app_user")
                .usingColumns("account", "password_hash", "role").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of(
                        "account", "timeline-" + UUID.randomUUID(),
                        "password_hash", passwordEncoder.encode("TimelineTest123!"),
                        "role", role)).longValue();
    }

    private Long insertTicket(Long studentId, LocalDateTime time) {
        TicketRow ticket = new TicketRow();
        ticket.setTitle("时间线验收");
        ticket.setDescription("自动测试后回滚");
        ticket.setLocation("302");
        ticket.setStudentId(studentId);
        ticket.setStatus(TicketStatus.PENDING);
        ticket.setCreatedAt(time);
        assertEquals(1, mapper.insert(ticket));
        assertNotNull(ticket.getId());
        return ticket.getId();
    }
}
