package campushelp.ticket;

import campushelp.exception.TicketForbiddenException;
import campushelp.exception.TicketStateException;
import campushelp.persistence.TicketLogMapper;
import campushelp.persistence.TicketLogRow;
import campushelp.persistence.TicketMapper;
import campushelp.persistence.TicketRow;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("mysql")
@EnabledIfSystemProperty(named = "learning.mysql.checks", matches = "true")
@Import(TicketAcceptanceTransactionTest.LogFailureConfiguration.class)
class TicketAcceptanceTransactionTest {
    @Autowired private TicketService ticketService;
    @Autowired private TicketMapper ticketMapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired @Qualifier("logFailureSwitch") private AtomicBoolean failLog;
    private TicketRow fixture;

    // No test-managed transaction: these calls must use the Service's own transaction.
    @BeforeEach
    void createIsolatedFixture() {
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        failLog.set(false);
        for (String table : new String[] {"ticket", "ticket_log"}) {
            assertEquals("InnoDB", jdbc.queryForObject("""
                SELECT ENGINE FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
                """, String.class, table));
        }
        fixture = new TicketRow();
        fixture.setTitle("接单业务事务验收");
        fixture.setDescription("仅供自动测试，测试后按生成编号清理");
        fixture.setLocation("学习环境302");
        fixture.setStudentId(1001L);
        fixture.setStatus(TicketStatus.PENDING);
        fixture.setCreatedAt(LocalDateTime.now());
        assertEquals(1, ticketMapper.insert(fixture));
        assertNotNull(fixture.getId());
    }

    @AfterEach
    void removeOnlyThisTestsFixture() {
        failLog.set(false);
        if (fixture != null && fixture.getId() != null) {
            jdbc.update("DELETE FROM ticket_log WHERE ticket_id = ?", fixture.getId());
            jdbc.update("DELETE FROM ticket WHERE id = ?", fixture.getId());
        }
    }

    @Test
    void successShouldCommitTheStateAndOneCorrectLog() {
        ticketService.acceptTicket(fixture.getId(), 2001L);

        assertEquals(TicketStatus.ACCEPTED, ticketMapper.findById(fixture.getId()).getStatus());
        assertEquals(2001L, ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(1L, logCount());
        var log = jdbc.queryForMap("""
            SELECT ticket_id, operator_id, action, created_at
            FROM ticket_log WHERE ticket_id = ?
            """, fixture.getId());
        assertEquals(fixture.getId().longValue(), ((Number) log.get("ticket_id")).longValue());
        assertEquals(2001L, ((Number) log.get("operator_id")).longValue());
        assertEquals("ACCEPT", log.get("action"));
        assertNotNull(log.get("created_at"));
    }

    @Test
    void failureAfterTheLogInsertShouldRollBackBothRealWrites() {
        failLog.set(true);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> ticketService.acceptTicket(fixture.getId(), 2001L));

        assertEquals("Simulated failure after the real log insert", failure.getMessage());
        TicketRow stored = ticketMapper.findById(fixture.getId());
        assertEquals(TicketStatus.PENDING, stored.getStatus());
        assertNull(stored.getAssigneeId());
        assertEquals(0L, logCount());
    }

    @Test
    void secondClaimShouldNotCreateAnotherLogOrChangeTheOwner() {
        ticketService.acceptTicket(fixture.getId(), 2001L);

        assertThrows(TicketStateException.class,
                () -> ticketService.acceptTicket(fixture.getId(), 2002L));
        assertEquals(2001L, ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(1L, logCount());
    }

    @Test
    void studentShouldNotChangeTheTicketOrCreateALog() {
        assertThrows(TicketForbiddenException.class,
                () -> ticketService.acceptTicket(fixture.getId(), 1001L));
        assertEquals(TicketStatus.PENDING, ticketMapper.findById(fixture.getId()).getStatus());
        assertNull(ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(0L, logCount());
    }

    @Test
    void startShouldCommitTheStateAndLogOnlyOnce() {
        ticketService.acceptTicket(fixture.getId(), 2001L);

        ticketService.startProcessingTicket(fixture.getId(), 2001L);

        assertEquals(TicketStatus.PROCESSING, ticketMapper.findById(fixture.getId()).getStatus());
        assertEquals(2001L, ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(2L, logCount());
        var started = jdbc.queryForMap("""
            SELECT operator_id, action FROM ticket_log
            WHERE ticket_id = ? AND action = 'START'
            """, fixture.getId());
        assertEquals(2001L, ((Number) started.get("operator_id")).longValue());
        assertEquals("START", started.get("action"));

        assertThrows(TicketStateException.class,
                () -> ticketService.startProcessingTicket(fixture.getId(), 2001L));
        assertEquals(2L, logCount());
    }

    @Test
    void failedStartLogShouldRestoreTheAcceptedStateAndKeepTheEarlierLog() {
        ticketService.acceptTicket(fixture.getId(), 2001L);
        failLog.set(true);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> ticketService.startProcessingTicket(fixture.getId(), 2001L));

        assertEquals("Simulated failure after the real log insert", failure.getMessage());
        assertEquals(TicketStatus.ACCEPTED, ticketMapper.findById(fixture.getId()).getStatus());
        assertEquals(2001L, ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(1L, logCount());
        assertEquals("ACCEPT", jdbc.queryForObject(
                "SELECT action FROM ticket_log WHERE ticket_id = ?", String.class, fixture.getId()));
    }

    @Test
    void anotherWorkerShouldNotStartOrAddALog() {
        ticketService.acceptTicket(fixture.getId(), 2001L);

        assertThrows(TicketForbiddenException.class,
                () -> ticketService.startProcessingTicket(fixture.getId(), 2002L));

        assertEquals(TicketStatus.ACCEPTED, ticketMapper.findById(fixture.getId()).getStatus());
        assertEquals(2001L, ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(1L, logCount());
    }

    @Test
    void closeShouldCommitOneCloseLogAndRejectRepeats() {
        ticketService.acceptTicket(fixture.getId(), 2001L);
        ticketService.startProcessingTicket(fixture.getId(), 2001L);

        ticketService.closeTicket(fixture.getId(), 2001L);

        assertEquals(TicketStatus.CLOSED, ticketMapper.findById(fixture.getId()).getStatus());
        assertEquals(2001L, ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(java.util.List.of("ACCEPT", "START", "CLOSE"),
                jdbc.queryForList("SELECT action FROM ticket_log WHERE ticket_id = ? ORDER BY id",
                        String.class, fixture.getId()));
        assertThrows(TicketStateException.class,
                () -> ticketService.closeTicket(fixture.getId(), 2001L));
        assertEquals(3L, logCount());
    }

    @Test
    void failedCloseLogShouldRestoreProcessingAndKeepEarlierLogs() {
        ticketService.acceptTicket(fixture.getId(), 2001L);
        ticketService.startProcessingTicket(fixture.getId(), 2001L);
        failLog.set(true);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> ticketService.closeTicket(fixture.getId(), 2001L));

        assertEquals("Simulated failure after the real log insert", failure.getMessage());
        assertEquals(TicketStatus.PROCESSING, ticketMapper.findById(fixture.getId()).getStatus());
        assertEquals(2001L, ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(java.util.List.of("ACCEPT", "START"),
                jdbc.queryForList("SELECT action FROM ticket_log WHERE ticket_id = ? ORDER BY id",
                        String.class, fixture.getId()));
    }

    @Test
    void anotherWorkerShouldNotCloseOrAddALog() {
        ticketService.acceptTicket(fixture.getId(), 2001L);
        ticketService.startProcessingTicket(fixture.getId(), 2001L);

        assertThrows(TicketForbiddenException.class,
                () -> ticketService.closeTicket(fixture.getId(), 2002L));

        assertEquals(TicketStatus.PROCESSING, ticketMapper.findById(fixture.getId()).getStatus());
        assertEquals(2001L, ticketMapper.findById(fixture.getId()).getAssigneeId());
        assertEquals(2L, logCount());
    }

    @Test
    void concurrentClaimsShouldHaveOneWinnerAndOneMatchingLog() throws Exception {
        Long ticketId = fixture.getId();
        CountDownLatch readyGate = new CountDownLatch(2);
        CountDownLatch startGate = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Boolean> first = executor.submit(
                    () -> tryAcceptTogether(readyGate, startGate, ticketId, 2001L));
            Future<Boolean> second = executor.submit(
                    () -> tryAcceptTogether(readyGate, startGate, ticketId, 2002L));

            try {
                assertTrue(readyGate.await(10, TimeUnit.SECONDS), "Both workers must be ready");
            } finally {
                startGate.countDown();
            }

            boolean firstSuccess = first.get(10, TimeUnit.SECONDS);
            boolean secondSuccess = second.get(10, TimeUnit.SECONDS);
            int successes = (firstSuccess ? 1 : 0) + (secondSuccess ? 1 : 0);
            assertEquals(1, successes);
            long winner = firstSuccess ? 2001L : 2002L;
            TicketRow stored = ticketMapper.findById(ticketId);
            assertEquals(TicketStatus.ACCEPTED, stored.getStatus());
            assertEquals(winner, stored.getAssigneeId());
            assertEquals(1L, logCount());
            var log = jdbc.queryForMap(
                    "SELECT operator_id, action FROM ticket_log WHERE ticket_id = ?", ticketId);
            assertEquals(winner, ((Number) log.get("operator_id")).longValue());
            assertEquals("ACCEPT", log.get("action"));
            System.out.printf("CONCURRENT_ACCEPT successes=%d assignee=%d acceptLogs=%d%n",
                    successes, winner, logCount());
        }
    }

    private boolean tryAcceptTogether(CountDownLatch readyGate, CountDownLatch startGate,
                                      Long ticketId, Long workerId) throws InterruptedException {
        readyGate.countDown();
        if (!startGate.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for the start gate");
        }
        try {
            ticketService.acceptTicket(ticketId, workerId);
            return true;
        } catch (TicketStateException conflict) {
            return false;
        }
    }

    private long logCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ticket_log WHERE ticket_id = ?",
                Long.class, fixture.getId());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class LogFailureConfiguration {
        @Bean
        AtomicBoolean logFailureSwitch() {
            return new AtomicBoolean(false);
        }

        @Bean
        @Primary
        TicketLogMapper transactionTestLogMapper(
                @Qualifier("ticketLogMapper") TicketLogMapper realMapper,
                @Qualifier("logFailureSwitch") AtomicBoolean failureSwitch) {
            // TicketLogMapper 现在有两个方法，lambda 不再成立，改为匿名类委托真实 Mapper。
            return new TicketLogMapper() {
                @Override
                public int insert(TicketLogRow log) {
                    int rows = realMapper.insert(log);
                    if (failureSwitch.get()) {
                        throw new IllegalStateException("Simulated failure after the real log insert");
                    }
                    return rows;
                }

                @Override
                public List<TicketLogRow> findLogsByTicketId(Long ticketId) {
                    return realMapper.findLogsByTicketId(ticketId);
                }
            };
        }
    }
}
