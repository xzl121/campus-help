package campushelp.ticket;

import campushelp.exception.TicketForbiddenException;
import campushelp.exception.TicketNotFoundException;
import campushelp.exception.TicketStateException;
import campushelp.exception.UnauthorizedException;
import campushelp.persistence.TicketMapper;
import campushelp.persistence.TicketLogMapper;
import campushelp.persistence.TicketLogRow;
import campushelp.persistence.TicketRow;
import campushelp.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {
    @Mock
    private TicketMapper ticketMapper;

    @Mock
    private UserService userService;

    @Mock
    private TicketLogMapper ticketLogMapper;

    @InjectMocks
    private TicketService ticketService;

    @Test
    void createShouldSetOwnershipAndInitialStateAndReturnGeneratedId() {
        when(ticketMapper.insert(any(TicketRow.class))).thenAnswer(invocation -> {
            TicketRow ticket = invocation.getArgument(0);
            ticket.setId(15L);
            return 1;
        });

        Long id = ticketService.createTicket("宿舍断网", "无法打开网页", "302", 1001L);

        assertEquals(15L, id);
        var calls = inOrder(userService, ticketMapper);
        calls.verify(userService).requireStudent(1001L);
        ArgumentCaptor<TicketRow> saved = ArgumentCaptor.forClass(TicketRow.class);
        calls.verify(ticketMapper).insert(saved.capture());
        TicketRow ticket = saved.getValue();
        assertEquals("宿舍断网", ticket.getTitle());
        assertEquals("无法打开网页", ticket.getDescription());
        assertEquals("302", ticket.getLocation());
        assertEquals(1001L, ticket.getStudentId());
        assertEquals(TicketStatus.PENDING, ticket.getStatus());
        assertNull(ticket.getAssigneeId());
        assertNotNull(ticket.getCreatedAt());
    }

    @Test
    void deniedUserShouldNeverInsertATicket() {
        doThrow(new TicketForbiddenException("只有学生才能提交工单"))
                .when(userService).requireStudent(2001L);

        assertThrows(TicketForbiddenException.class,
                () -> ticketService.createTicket("宿舍断网", "无法打开网页", "302", 2001L));
        verifyNoInteractions(ticketMapper);
    }

    @Test
    void workerShouldAcceptAnExistingPendingTicket() {
        when(ticketMapper.findById(12L)).thenReturn(pendingTicket());
        when(ticketMapper.acceptIfPending(12L, 2001L)).thenReturn(1);

        assertDoesNotThrow(() -> ticketService.acceptTicket(12L, 2001L));

        var calls = inOrder(userService, ticketMapper);
        calls.verify(userService).requireWorker(2001L);
        calls.verify(ticketMapper).findById(12L);
        calls.verify(ticketMapper).acceptIfPending(12L, 2001L);

        ArgumentCaptor<TicketLogRow> savedLog = ArgumentCaptor.forClass(TicketLogRow.class);
        verify(ticketLogMapper).insert(savedLog.capture());
        assertEquals(12L, savedLog.getValue().getTicketId());
        assertEquals(2001L, savedLog.getValue().getOperatorId());
        assertEquals(TicketAction.ACCEPT, savedLog.getValue().getAction());
        assertNotNull(savedLog.getValue().getCreatedAt());
    }

    @Test
    void zeroUpdatedRowsShouldBeAStateConflict() {
        when(ticketMapper.findById(12L)).thenReturn(pendingTicket());
        when(ticketMapper.acceptIfPending(12L, 2001L)).thenReturn(0);

        assertThrows(TicketStateException.class,
                () -> ticketService.acceptTicket(12L, 2001L));
        verifyNoInteractions(ticketLogMapper);
    }

    @Test
    void missingTicketShouldNotBeUpdated() {
        when(ticketMapper.findById(12L)).thenReturn(null);

        assertThrows(TicketNotFoundException.class,
                () -> ticketService.acceptTicket(12L, 2001L));
        verify(ticketMapper, never()).acceptIfPending(any(), any());
    }

    @Test
    void studentShouldNotLookUpOrAcceptATicket() {
        doThrow(new TicketForbiddenException("只有工作人员才能操作"))
                .when(userService).requireWorker(1001L);

        assertThrows(TicketForbiddenException.class,
                () -> ticketService.acceptTicket(12L, 1001L));
        verifyNoInteractions(ticketMapper);
    }

    @Test
    void closeShouldUseTheCloseUpdateAfterWorkerAndOwnerChecks() {
        when(ticketMapper.findById(12L)).thenReturn(assignedTicket(TicketStatus.PROCESSING));
        when(ticketMapper.closeIfProcessing(12L, 2001L)).thenReturn(1);

        assertDoesNotThrow(() -> ticketService.closeTicket(12L, 2001L));

        var calls = inOrder(userService, ticketMapper);
        calls.verify(userService).requireWorker(2001L);
        calls.verify(ticketMapper).findById(12L);
        calls.verify(ticketMapper).closeIfProcessing(12L, 2001L);
        verify(ticketMapper, never()).startIfAccepted(any(), any());
    }

    @Test
    void closeShouldRejectAnAcceptedTicketWhenTheUpdateReturnsZero() {
        when(ticketMapper.findById(12L)).thenReturn(assignedTicket(TicketStatus.ACCEPTED));
        when(ticketMapper.closeIfProcessing(12L, 2001L)).thenReturn(0);

        assertThrows(TicketStateException.class,
                () -> ticketService.closeTicket(12L, 2001L));
        verify(ticketMapper).closeIfProcessing(12L, 2001L);
    }

    @Test
    void anotherWorkerShouldNotExecuteAnyCloseUpdate() {
        when(ticketMapper.findById(12L)).thenReturn(assignedTicket(TicketStatus.PROCESSING));

        assertThrows(TicketForbiddenException.class,
                () -> ticketService.closeTicket(12L, 2002L));
        verify(ticketMapper, never()).closeIfProcessing(any(), any());
        verify(ticketMapper, never()).startIfAccepted(any(), any());
    }

    @ParameterizedTest
    @CsvSource({"0,10", "-2147483648,10", "1,0", "1,51"})
    void invalidPagingShouldNotQueryTickets(int page, int size) {
        assertThrows(IllegalArgumentException.class,
                () -> ticketService.listForStudent(1001L, page, size));
        verifyNoInteractions(ticketMapper);
    }

    @Test
    void secondPageShouldPassTheOffsetAndSizeToTheMapper() {
        when(ticketMapper.countByStudentId(1001L)).thenReturn(2L);
        when(ticketMapper.findByStudentId(1001L, 2L, 2)).thenReturn(java.util.List.of());

        var response = ticketService.listForStudent(1001L, 2, 2);
        assertEquals(2L, response.total());
        assertEquals(2, response.page());
        assertEquals(2, response.size());
        assertEquals(java.util.List.of(), response.items());

        verify(ticketMapper).findByStudentId(1001L, 2L, 2);
    }

    @Test
    void largePageShouldKeepTheOffsetAsALong() {
        when(ticketMapper.countByStudentId(1001L)).thenReturn(3L);
        when(ticketMapper.findByStudentId(1001L, 107_374_182_300L, 50))
                .thenReturn(java.util.List.of());

        var response = ticketService.listForStudent(1001L, Integer.MAX_VALUE, 50);
        assertEquals(3L, response.total());
        assertEquals(Integer.MAX_VALUE, response.page());
        assertEquals(50, response.size());
        assertEquals(java.util.List.of(), response.items());

        verify(ticketMapper).findByStudentId(1001L, 107_374_182_300L, 50);
    }

    @ParameterizedTest
    @CsvSource({"0,10", "-2147483648,10", "1,0", "1,51"})
    void invalidWorkerPagingShouldNotQueryTickets(int page, int size) {
        assertThrows(IllegalArgumentException.class,
                () -> ticketService.listMyProcessing(2001L, page, size));
        verifyNoInteractions(ticketMapper);
    }

    @Test
    void processingPagesShouldRejectStudentsAndMissingSessionsBeforeQueryingTickets() {
        doThrow(new TicketForbiddenException("只有工作人员才能操作"))
                .when(userService).requireWorker(1001L);
        doThrow(new UnauthorizedException("请先登录"))
                .when(userService).requireWorker(null);

        assertThrows(TicketForbiddenException.class,
                () -> ticketService.listMyProcessing(1001L, 1, 10));
        assertThrows(UnauthorizedException.class,
                () -> ticketService.listMyProcessing(null, 1, 10));
        verifyNoInteractions(ticketMapper);
    }

    private TicketRow assignedTicket(TicketStatus status) {
        TicketRow ticket = pendingTicket();
        ticket.setStatus(status);
        ticket.setAssigneeId(2001L);
        return ticket;
    }

    private TicketRow pendingTicket() {
        TicketRow ticket = new TicketRow();
        ticket.setId(12L);
        ticket.setStudentId(1001L);
        ticket.setStatus(TicketStatus.PENDING);
        return ticket;
    }
}
