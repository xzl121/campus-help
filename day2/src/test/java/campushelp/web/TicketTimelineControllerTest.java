package campushelp.web;

import campushelp.exception.TicketNotFoundException;
import campushelp.exception.UnauthorizedException;
import campushelp.ticket.TicketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class TicketTimelineControllerTest {
    @Mock
    private TicketService service;

    private MockMvc mvc;
    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new TicketController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new CurrentUserIdArgumentResolver())
                .build();
        session = new MockHttpSession();
        session.setAttribute("userId", 1001L);
    }

    @Test
    void timelineShouldExposeTicketAndOrderedLogs() throws Exception {
        when(service.getTimeline(12L, 1001L)).thenReturn(timeline());

        mvc.perform(get("/tickets/12/timeline").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.id").value(12))
                .andExpect(jsonPath("$.ticket.status").value("CLOSED"))
                .andExpect(jsonPath("$.logs.length()").value(2))
                .andExpect(jsonPath("$.logs[0].operatorId").value(2001))
                .andExpect(jsonPath("$.logs[0].operatorAccount").value("worker01"))
                .andExpect(jsonPath("$.logs[0].action").value("ACCEPT"))
                .andExpect(jsonPath("$.logs[1].action").value("CLOSE"))
                .andExpect(jsonPath("$.ticket.ticketId").doesNotExist())
                .andExpect(jsonPath("$.logs[0].ticketId").doesNotExist());

        verify(service).getTimeline(12L, 1001L);
    }

    @Test
    void timelineWithoutLoginShouldReturn401() throws Exception {
        when(service.getTimeline(12L, null)).thenThrow(new UnauthorizedException("请先登录"));

        mvc.perform(get("/tickets/12/timeline"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("请先登录"));
    }

    @Test
    void timelineForAStrangerShouldReturn404SameAsMissing() throws Exception {
        when(service.getTimeline(12L, 1001L))
                .thenThrow(new TicketNotFoundException("工单不存在"));

        mvc.perform(get("/tickets/12/timeline").session(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("工单不存在"));
    }

    @Test
    void timelineForAMissingTicketShouldReturn404() throws Exception {
        when(service.getTimeline(12L, 1001L))
                .thenThrow(new TicketNotFoundException("工单不存在"));

        mvc.perform(get("/tickets/12/timeline").session(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("工单不存在"));
    }

    @Test
    void pendingShouldReturnThePagedObjectAndIgnoreAForgedWorkerId() throws Exception {
        session.setAttribute("userId", 2001L);
        when(service.listPendingForWorker(2001L, 2, 5))
                .thenReturn(new TicketPageResponse(9L, 2, 5, List.of()));

        mvc.perform(get("/tickets/pending").session(session)
                        .param("page", "2").param("size", "5").param("workerId", "9999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(9))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.items.length()").value(0));

        verify(service).listPendingForWorker(2001L, 2, 5);
    }

    @Test
    void pendingWithAnInvalidRangeShouldReturn400() throws Exception {
        session.setAttribute("userId", 2001L);
        when(service.listPendingForWorker(2001L, 0, 10))
                .thenThrow(new IllegalArgumentException("参数不合法"));

        mvc.perform(get("/tickets/pending").session(session).param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("参数不合法"));
    }

    private TicketTimelineResponse timeline() {
        TicketDetailResponse ticket = new TicketDetailResponse(
                12L, "宿舍断网", "无法打开网页", "302", "CLOSED", 2001L,
                LocalDateTime.of(2026, 1, 1, 9, 0));
        return new TicketTimelineResponse(ticket, List.of(
                new TicketTimelineResponse.LogItem(1L, 2001L, "worker01", "ACCEPT",
                        LocalDateTime.of(2026, 1, 1, 10, 0)),
                new TicketTimelineResponse.LogItem(2L, 2001L, "worker01", "CLOSE",
                        LocalDateTime.of(2026, 1, 1, 11, 0))
        ));
    }
}
