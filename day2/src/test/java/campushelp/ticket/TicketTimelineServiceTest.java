package campushelp.ticket;

import campushelp.exception.TicketNotFoundException;
import campushelp.exception.UnauthorizedException;
import campushelp.persistence.AppUserRow;
import campushelp.persistence.TicketLogMapper;
import campushelp.persistence.TicketLogRow;
import campushelp.persistence.TicketMapper;
import campushelp.persistence.TicketRow;
import campushelp.user.Role;
import campushelp.user.UserService;
import campushelp.web.TicketTimelineResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 参与者可见矩阵 + 时间线组装 + 批量查询（N+1 治理）。
 */
@ExtendWith(MockitoExtension.class)
class TicketTimelineServiceTest {
    @Mock
    private TicketMapper ticketMapper;

    @Mock
    private UserService userService;

    @Mock
    private TicketLogMapper ticketLogMapper;

    @org.mockito.InjectMocks
    private TicketService ticketService;

    @Test
    void studentShouldSeeHisOwnTicket() {
        when(userService.requireUser(1001L)).thenReturn(appUser(1001L, Role.STUDENT));
        when(ticketMapper.findById(12L)).thenReturn(ticket(1001L, null, TicketStatus.PENDING));

        var detail = ticketService.getDetail(12L, 1001L);

        assertEquals(12L, detail.id());
        assertEquals(TicketStatus.PENDING.name(), detail.status());
    }

    @Test
    void otherStudentShouldGetNotFoundInsteadOfForbidden() {
        when(userService.requireUser(1002L)).thenReturn(appUser(1002L, Role.STUDENT));
        when(ticketMapper.findById(12L)).thenReturn(ticket(1001L, null, TicketStatus.PENDING));

        // 不区分"不存在"与"无权"：否则可凭状态码逐个试编号，枚举出他人的工单
        assertThrows(TicketNotFoundException.class, () -> ticketService.getDetail(12L, 1002L));
    }

    @Test
    void assigneeWorkerShouldSeeHisAcceptedTicket() {
        when(userService.requireUser(2001L)).thenReturn(appUser(2001L, Role.WORKER));
        when(ticketMapper.findById(12L)).thenReturn(ticket(1001L, 2001L, TicketStatus.PROCESSING));

        assertDoesNotThrow(() -> ticketService.getDetail(12L, 2001L));
    }

    @Test
    void workerShouldSeeAnyPendingTicketEvenIfNotAssignedToHim() {
        when(userService.requireUser(2002L)).thenReturn(appUser(2002L, Role.WORKER));
        when(ticketMapper.findById(12L)).thenReturn(ticket(1001L, null, TicketStatus.PENDING));

        assertDoesNotThrow(() -> ticketService.getDetail(12L, 2002L));
    }

    @Test
    void workerShouldGetNotFoundForAnotherWorkersNonPendingTicket() {
        when(userService.requireUser(2002L)).thenReturn(appUser(2002L, Role.WORKER));
        when(ticketMapper.findById(12L)).thenReturn(ticket(1001L, 2001L, TicketStatus.PROCESSING));

        assertThrows(TicketNotFoundException.class, () -> ticketService.getDetail(12L, 2002L));
    }

    @Test
    void anonymousUserShouldBeUnauthorized() {
        when(userService.requireUser(isNull())).thenThrow(new UnauthorizedException("请先登录"));

        assertThrows(UnauthorizedException.class, () -> ticketService.getDetail(12L, null));
        verifyNoInteractions(ticketMapper);
    }

    @Test
    void missingTicketShouldBeNotFoundAfterIdentityCheck() {
        when(userService.requireUser(1001L)).thenReturn(appUser(1001L, Role.STUDENT));
        when(ticketMapper.findById(12L)).thenReturn(null);

        assertThrows(TicketNotFoundException.class, () -> ticketService.getDetail(12L, 1001L));
    }

    @Test
    void timelineShouldKeepLogOrderAndTranslateOperatorAccounts() {
        LocalDateTime base = LocalDateTime.of(2026, 1, 1, 10, 0);
        when(userService.requireUser(1001L)).thenReturn(appUser(1001L, Role.STUDENT));
        when(ticketMapper.findById(12L)).thenReturn(ticket(1001L, 2001L, TicketStatus.CLOSED));
        when(ticketLogMapper.findLogsByTicketId(12L)).thenReturn(List.of(
                logEntry(1L, 2001L, TicketAction.ACCEPT, base),
                logEntry(2L, 2001L, TicketAction.START, base.plusMinutes(5)),
                logEntry(3L, 2002L, TicketAction.CLOSE, base.plusHours(1))
        ));
        when(userService.findAccountsByIds(anyList()))
                .thenReturn(Map.of(2001L, "worker01", 2002L, "worker02"));

        TicketTimelineResponse timeline = ticketService.getTimeline(12L, 1001L);

        assertEquals(12L, timeline.ticket().id());
        assertEquals(List.of(TicketAction.ACCEPT.name(), TicketAction.START.name(), TicketAction.CLOSE.name()),
                timeline.logs().stream()
                        .map(TicketTimelineResponse.LogItem::action).toList());
        assertEquals(List.of("worker01", "worker01", "worker02"),
                timeline.logs().stream()
                        .map(TicketTimelineResponse.LogItem::operatorAccount).toList());
        assertEquals(base, timeline.logs().get(0).createdAt());
    }

    @Test
    @SuppressWarnings("unchecked")
    void operatorsShouldBeResolvedWithOneBatchQueryInsteadOfOnePerLog() {
        LocalDateTime base = LocalDateTime.of(2026, 1, 1, 10, 0);
        when(userService.requireUser(1001L)).thenReturn(appUser(1001L, Role.STUDENT));
        when(ticketMapper.findById(12L)).thenReturn(ticket(1001L, 2001L, TicketStatus.CLOSED));
        when(ticketLogMapper.findLogsByTicketId(12L)).thenReturn(List.of(
                logEntry(1L, 2001L, TicketAction.ACCEPT, base),
                logEntry(2L, 2001L, TicketAction.START, base.plusMinutes(5)),
                logEntry(3L, 2002L, TicketAction.CLOSE, base.plusHours(1))
        ));
        when(userService.findAccountsByIds(anyList()))
                .thenReturn(Map.of(2001L, "worker01", 2002L, "worker02"));

        ticketService.getTimeline(12L, 1001L);

        ArgumentCaptor<List<Long>> captured = ArgumentCaptor.forClass(List.class);
        // 三条日志、两个不同操作人：批量查询恰好一次，且已去重
        verify(userService, times(1)).findAccountsByIds(captured.capture());
        assertEquals(List.of(2001L, 2002L), captured.getValue());
        verify(userService, times(1)).requireUser(1001L);
        verify(ticketLogMapper, times(1)).findLogsByTicketId(12L);
    }

    @Test
    void timelineWithoutLogsShouldReturnEmptyList() {
        when(userService.requireUser(1001L)).thenReturn(appUser(1001L, Role.STUDENT));
        when(ticketMapper.findById(12L)).thenReturn(ticket(1001L, null, TicketStatus.PENDING));
        when(ticketLogMapper.findLogsByTicketId(12L)).thenReturn(List.of());
        when(userService.findAccountsByIds(List.of())).thenReturn(Map.of());

        TicketTimelineResponse timeline = ticketService.getTimeline(12L, 1001L);

        assertTrue(timeline.logs().isEmpty());
        assertEquals(TicketStatus.PENDING.name(), timeline.ticket().status());
    }

    @Test
    void pendingPageShouldCarryTotalAndPageMetadata() {
        when(ticketMapper.countPending()).thenReturn(23L);
        when(ticketMapper.findPendingPage(40L, 10))
                .thenReturn(List.of(ticket(1001L, null, TicketStatus.PENDING)));

        var response = ticketService.listPendingForWorker(2001L, 5, 10);

        assertEquals(23L, response.total());
        assertEquals(5, response.page());
        assertEquals(10, response.size());
        assertEquals(1, response.items().size());
        verify(ticketMapper).findPendingPage(40L, 10);
    }

    @Test
    void invalidPendingPagingShouldNotQueryTickets() {
        assertThrows(IllegalArgumentException.class,
                () -> ticketService.listPendingForWorker(2001L, 0, 10));
        verifyNoInteractions(ticketMapper);
    }

    private AppUserRow appUser(Long id, Role role) {
        AppUserRow user = new AppUserRow();
        user.setId(id);
        user.setRole(role);
        user.setAccount(role == Role.STUDENT ? "student01" : "worker01");
        return user;
    }

    private TicketRow ticket(Long studentId, Long assigneeId, TicketStatus status) {
        TicketRow ticket = new TicketRow();
        ticket.setId(12L);
        ticket.setTitle("宿舍断网");
        ticket.setDescription("无法打开网页");
        ticket.setLocation("302");
        ticket.setStudentId(studentId);
        ticket.setStatus(status);
        ticket.setAssigneeId(assigneeId);
        ticket.setCreatedAt(LocalDateTime.of(2026, 1, 1, 9, 0));
        return ticket;
    }

    private TicketLogRow logEntry(Long id, Long operatorId, TicketAction action, LocalDateTime at) {
        TicketLogRow entry = new TicketLogRow();
        entry.setId(id);
        entry.setTicketId(12L);
        entry.setOperatorId(operatorId);
        entry.setAction(action);
        entry.setCreatedAt(at);
        return entry;
    }
}
