package campushelp.persistence;

import campushelp.ticket.TicketStatus;

import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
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
class TicketMapperInsertTest {

    @Autowired
    private TicketMapper mapper;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void requireTransactionalTable() {
        // Verify rollback support before writing test rows.
        String engine = jdbc.queryForObject("""
                SELECT ENGINE FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ticket'
                """, String.class);
        assertEquals("InnoDB", engine);
    }

    @Test
    @Transactional
    void insertShouldReturnOneAndFillGeneratedId() {
        TicketRow ticket = new TicketRow();
        ticket.setTitle("第二天插入验收");
        ticket.setDescription("检查参数绑定和生成编号");
        ticket.setLocation("三号楼302");
        ticket.setStudentId(1001L);
        ticket.setStatus(TicketStatus.PENDING);
        ticket.setAssigneeId(null);
        ticket.setCreatedAt(LocalDateTime.now().withNano(0));
        assertNull(ticket.getId());

        int rows = mapper.insert(ticket);

        assertEquals(1, rows);
        assertNotNull(ticket.getId());
        assertTrue(ticket.getId() > 0);

        // Independently check the insert SQL through JDBC.
        Map<String, Object> stored = jdbc.queryForMap("""
                SELECT title, description, location, student_id, status, assignee_id
                FROM ticket WHERE id = ?
                """, ticket.getId());
        assertEquals(ticket.getTitle(), stored.get("title"));
        assertEquals(ticket.getDescription(), stored.get("description"));
        assertEquals(ticket.getLocation(), stored.get("location"));
        assertEquals(1001L, ((Number) stored.get("student_id")).longValue());
        assertEquals(TicketStatus.PENDING.name(), stored.get("status"));
        assertNull(stored.get("assignee_id"));
        java.sql.Timestamp storedTime = jdbc.queryForObject(
                "SELECT created_at FROM ticket WHERE id = ?", java.sql.Timestamp.class, ticket.getId());
        assertNotNull(storedTime);
        assertEquals(ticket.getCreatedAt(), storedTime.toLocalDateTime());
    }

    @Test
    @Transactional
    void findByIdShouldSelectTheRightTicketAndMapEveryField() {
        TicketRow first = newTicket("宿舍网络故障", "无法打开网页", "三号楼302", 1001L, TicketStatus.PENDING, null);
        TicketRow second = newTicket("打印机故障", "无法打印文档", "图书馆一楼", 1002L, TicketStatus.ACCEPTED, 2002L);

        assertEquals(1, mapper.insert(first));
        assertEquals(1, mapper.insert(second));
        assertNotNull(first.getId());
        assertNotNull(second.getId());
        assertNotEquals(first.getId(), second.getId());

        assertSameFields(first, mapper.findById(first.getId()));
        assertSameFields(second, mapper.findById(second.getId()));
    }

    @Test
    @Transactional
    void acceptShouldClaimOnlyTheTargetPendingTicketOnce() {
        TicketRow target = newTicket("接单条件更新验收", "检查负责人不会被覆盖", "302", 1001L, TicketStatus.PENDING, null);
        TicketRow unrelated = newTicket("另一张待接单工单", "检查更新范围", "303", 1001L, TicketStatus.PENDING, null);
        assertEquals(1, mapper.insert(target));
        assertEquals(1, mapper.insert(unrelated));

        assertEquals(1, mapper.acceptIfPending(target.getId(), 2001L));
        assertEquals(0, mapper.acceptIfPending(target.getId(), 2002L));

        Map<String, Object> stored = jdbc.queryForMap(
                "SELECT status, assignee_id FROM ticket WHERE id = ?", target.getId());
        assertEquals(TicketStatus.ACCEPTED.name(), stored.get("status"));
        assertEquals(2001L, ((Number) stored.get("assignee_id")).longValue());
        assertSameFields(unrelated, mapper.findById(unrelated.getId()));

        var pending = mapper.findPendingPage(0, 100);
        assertTrue(pending.stream().noneMatch(ticket -> target.getId().equals(ticket.getId())));
        assertTrue(pending.stream().anyMatch(ticket -> unrelated.getId().equals(ticket.getId())));
    }

    @Test
    @Transactional
    void startShouldRequireTheAssigneeAndAcceptedState() {
        TicketRow target = newTicket("开始处理条件验收", "检查状态和负责人", "302", 1001L, TicketStatus.ACCEPTED, 2001L);
        TicketRow unrelated = newTicket("另一张已接单工单", "检查更新范围", "303", 1002L, TicketStatus.ACCEPTED, 2001L);
        TicketRow closed = newTicket("已关闭工单", "关闭后不能重新开始", "304", 1001L, TicketStatus.CLOSED, 2001L);
        assertEquals(1, mapper.insert(target));
        assertEquals(1, mapper.insert(unrelated));
        assertEquals(1, mapper.insert(closed));

        assertEquals(0, mapper.startIfAccepted(target.getId(), 2002L));
        assertSameFields(target, mapper.findById(target.getId()));
        assertEquals(0, mapper.startIfAccepted(closed.getId(), 2001L));
        assertSameFields(closed, mapper.findById(closed.getId()));

        assertEquals(1, mapper.startIfAccepted(target.getId(), 2001L));
        assertEquals(0, mapper.startIfAccepted(target.getId(), 2001L));

        Map<String, Object> stored = jdbc.queryForMap(
                "SELECT status, assignee_id FROM ticket WHERE id = ?", target.getId());
        assertEquals(TicketStatus.PROCESSING.name(), stored.get("status"));
        assertEquals(2001L, ((Number) stored.get("assignee_id")).longValue());
        target.setStatus(TicketStatus.PROCESSING);
        assertSameFields(target, mapper.findById(target.getId()));
        assertSameFields(unrelated, mapper.findById(unrelated.getId()));
    }

    @Test
    @Transactional
    void closeShouldRequireTheAssigneeAndProcessingState() {
        TicketRow target = newTicket("关闭工单条件验收", "检查负责人和处理状态", "302", 1001L, TicketStatus.PROCESSING, 2001L);
        TicketRow unrelated = newTicket("另一张处理中工单", "检查更新范围", "303", 1002L, TicketStatus.PROCESSING, 2001L);
        TicketRow accepted = newTicket("尚未开始处理的工单", "不能跳过处理中状态", "304", 1001L, TicketStatus.ACCEPTED, 2001L);
        assertEquals(1, mapper.insert(target));
        assertEquals(1, mapper.insert(unrelated));
        assertEquals(1, mapper.insert(accepted));

        assertEquals(0, mapper.closeIfProcessing(target.getId(), 2002L));
        assertSameFields(target, mapper.findById(target.getId()));
        assertEquals(0, mapper.closeIfProcessing(accepted.getId(), 2001L));
        assertSameFields(accepted, mapper.findById(accepted.getId()));

        assertEquals(1, mapper.closeIfProcessing(target.getId(), 2001L));
        assertEquals(0, mapper.closeIfProcessing(target.getId(), 2001L));

        Map<String, Object> stored = jdbc.queryForMap(
                "SELECT status, assignee_id FROM ticket WHERE id = ?", target.getId());
        assertEquals(TicketStatus.CLOSED.name(), stored.get("status"));
        assertEquals(2001L, ((Number) stored.get("assignee_id")).longValue());
        target.setStatus(TicketStatus.CLOSED);
        assertSameFields(target, mapper.findById(target.getId()));
        assertSameFields(unrelated, mapper.findById(unrelated.getId()));
    }

    private TicketRow newTicket(String title, String description, String location,
                                Long studentId, TicketStatus status, Long assigneeId) {
        TicketRow ticket = new TicketRow();
        ticket.setTitle(title);
        ticket.setDescription(description);
        ticket.setLocation(location);
        ticket.setStudentId(studentId);
        ticket.setStatus(status);
        ticket.setAssigneeId(assigneeId);
        // The table stores microseconds, so use a representable timestamp.
        ticket.setCreatedAt(LocalDateTime.now().withNano(123456000));
        return ticket;
    }

    private void assertSameFields(TicketRow expected, TicketRow actual) {
        assertNotNull(actual);
        assertEquals(expected.getId(), actual.getId());
        assertEquals(expected.getTitle(), actual.getTitle());
        assertEquals(expected.getDescription(), actual.getDescription());
        assertEquals(expected.getLocation(), actual.getLocation());
        assertEquals(expected.getStudentId(), actual.getStudentId());
        assertEquals(expected.getStatus(), actual.getStatus());
        assertEquals(expected.getAssigneeId(), actual.getAssigneeId());
        assertEquals(expected.getCreatedAt(), actual.getCreatedAt());
    }
}
