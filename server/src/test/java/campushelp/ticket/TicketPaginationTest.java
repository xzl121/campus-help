package campushelp.ticket;

import campushelp.persistence.TicketMapper;
import campushelp.persistence.TicketRow;
import campushelp.web.TicketDetailResponse;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("mysql")
@EnabledIfSystemProperty(named = "learning.mysql.checks", matches = "true")
@Transactional
class TicketPaginationTest {
    @Autowired private TicketService service;
    @Autowired private TicketMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;

    @BeforeEach
    void requireRollbackSupport() {
        for (String table : List.of("ticket", "app_user")) {
            assertEquals("InnoDB", jdbc.queryForObject("""
                SELECT ENGINE FROM information_schema.TABLES
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
                """, String.class, table));
        }
    }

    @Test
    void pagesShouldBeOrderedDisjointAndLimitedToTheCurrentStudent() {
        Long studentId = createStudent();
        Long otherStudentId = createStudent();
        LocalDateTime sameTime = LocalDateTime.of(2026, 1, 1, 12, 0);
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(insertTicket(studentId, sameTime, "分页验收" + i));
        }
        Long otherId = insertTicket(otherStudentId, sameTime.plusDays(1), "其他学生的工单");

        assertEquals(5L, mapper.countByStudentId(studentId));
        assertEquals(1L, mapper.countByStudentId(otherStudentId));
        assertPage(studentId, 1, 2, 5L, List.of(ids.get(4), ids.get(3)));
        assertPage(studentId, 2, 2, 5L, List.of(ids.get(2), ids.get(1)));
        assertPage(studentId, 3, 2, 5L, List.of(ids.get(0)));
        assertPage(studentId, 4, 2, 5L, List.of());
        assertEquals(5L, mapper.countByStudentId(studentId));
        assertPage(otherStudentId, 1, 2, 1L, List.of(otherId));
    }

    @Test
    void anEmptyStudentAndAVeryLargePageShouldReturnEmptyLists() {
        Long studentId = createStudent();
        assertEquals(0L, mapper.countByStudentId(studentId));
        assertPage(studentId, 1, 10, 0L, List.of());
        assertPage(studentId, Integer.MAX_VALUE, 50, 0L, List.of());
    }

    @Test
    void processingPagesShouldFilterBothWorkerAndStatusAndOrderByTimeThenId() {
        Long studentId = createStudent();
        Long workerId = createUser("WORKER");
        Long otherWorkerId = createUser("WORKER");
        LocalDateTime time = LocalDateTime.of(2026, 1, 1, 12, 0);
        Long newest = insertAssignedTicket(studentId, workerId, TicketStatus.PROCESSING, time.plusDays(1));
        Long older = insertAssignedTicket(studentId, workerId, TicketStatus.PROCESSING, time.minusDays(1));
        Long tiedFirst = insertAssignedTicket(studentId, workerId, TicketStatus.PROCESSING, time);
        Long tiedSecond = insertAssignedTicket(studentId, workerId, TicketStatus.PROCESSING, time);
        Long other = insertAssignedTicket(studentId, otherWorkerId, TicketStatus.PROCESSING, time.plusDays(2));
        insertAssignedTicket(studentId, workerId, TicketStatus.ACCEPTED, time.plusDays(3));
        insertAssignedTicket(studentId, workerId, TicketStatus.CLOSED, time.plusDays(3));
        insertTicket(studentId, time.plusDays(3), "未接单");

        assertEquals(4L, mapper.countProcessingByWorkerId(workerId));
        assertEquals(1L, mapper.countProcessingByWorkerId(otherWorkerId));
        var first = service.listMyProcessing(workerId, 1, 3);
        assertEquals(4L, first.total());
        assertEquals(1, first.page());
        assertEquals(3, first.size());
        assertEquals(List.of(newest, tiedSecond, tiedFirst),
                first.items().stream().map(TicketDetailResponse::id).toList());
        assertTrue(first.items().stream().allMatch(item ->
                TicketStatus.PROCESSING.name().equals(item.status())
                        && workerId.equals(item.assigneeId())));
        assertEquals("自动测试后回滚", first.items().get(0).description());
        assertEquals(time.plusDays(1), first.items().get(0).createdAt());

        var last = service.listMyProcessing(workerId, 2, 3);
        assertEquals(4L, last.total());
        assertEquals(2, last.page());
        assertEquals(3, last.size());
        assertEquals(List.of(older), last.items().stream().map(TicketDetailResponse::id).toList());
        var beyond = service.listMyProcessing(workerId, 3, 3);
        assertEquals(4L, beyond.total());
        assertTrue(beyond.items().isEmpty());
        var otherPage = service.listMyProcessing(otherWorkerId, 1, 10);
        assertEquals(1L, otherPage.total());
        assertEquals(List.of(other), otherPage.items().stream().map(TicketDetailResponse::id).toList());
    }

    @Test
    void workerWithNoProcessingTicketsShouldHaveAnEmptyPageIncludingAtLargeOffsets() {
        Long workerId = createUser("WORKER");
        for (int page : List.of(1, Integer.MAX_VALUE)) {
            var response = service.listMyProcessing(workerId, page, 50);
            assertEquals(0L, response.total());
            assertEquals(page, response.page());
            assertEquals(50, response.size());
            assertTrue(response.items().isEmpty());
        }
    }

    private Long insertAssignedTicket(Long studentId, Long workerId, TicketStatus status,
                                      LocalDateTime time) {
        Long id = insertTicket(studentId, time, "工作人员分页验收");
        // 枚举必须显式转成名称：JdbcTemplate 会把枚举当 Serializable 序列化写入 VARCHAR 列
        assertEquals(1, jdbc.update("UPDATE ticket SET status = ?, assignee_id = ? WHERE id = ?",
                status.name(), workerId, id));
        return id;
    }

    private Long createStudent() {
        return createUser("STUDENT");
    }

    private Long createUser(String role) {
        return new SimpleJdbcInsert(jdbc).withTableName("app_user")
                .usingColumns("account", "password_hash", "role").usingGeneratedKeyColumns("id")
                .executeAndReturnKey(Map.of(
                        "account", "paging-" + UUID.randomUUID(),
                        "password_hash", passwordEncoder.encode("PaginationTest123!"),
                        "role", role)).longValue();
    }

    private Long insertTicket(Long studentId, LocalDateTime time, String title) {
        TicketRow ticket = new TicketRow();
        ticket.setTitle(title);
        ticket.setDescription("自动测试后回滚");
        ticket.setLocation("302");
        ticket.setStudentId(studentId);
        ticket.setStatus(TicketStatus.PENDING);
        ticket.setCreatedAt(time);
        assertEquals(1, mapper.insert(ticket));
        assertNotNull(ticket.getId());
        return ticket.getId();
    }

    private void assertPage(Long studentId, int page, int size, long total, List<Long> expectedIds) {
        var response = service.listForStudent(studentId, page, size);
        assertEquals(total, response.total());
        assertEquals(page, response.page());
        assertEquals(size, response.size());
        assertEquals(expectedIds, response.items().stream().map(TicketDetailResponse::id).toList());
    }
}
