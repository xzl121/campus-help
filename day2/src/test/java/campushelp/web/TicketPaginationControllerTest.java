package campushelp.web;

import campushelp.ticket.TicketService;
import campushelp.exception.TicketForbiddenException;
import campushelp.exception.UnauthorizedException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class TicketPaginationControllerTest {
    @Mock private TicketService service;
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
    void defaultsShouldUseTheSessionIdentityDespiteForgedParameters() throws Exception {
        when(service.listForStudent(1001L, 1, 10))
                .thenReturn(new TicketPageResponse(0L, 1, 10, List.of()));
        mvc.perform(get("/tickets/me").session(session).param("studentId", "1002"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"total\":0,\"page\":1,\"size\":10,\"items\":[]}"));
        verify(service).listForStudent(1001L, 1, 10);
    }

    @Test
    void explicitParametersShouldReachTheService() throws Exception {
        var item = new TicketDetailResponse(37L, "分页结果", "第三页", "302", "PENDING", null,
                LocalDateTime.of(2026, 1, 1, 12, 0));
        when(service.listForStudent(1001L, 3, 2))
                .thenReturn(new TicketPageResponse(5L, 3, 2, List.of(item)));
        mvc.perform(get("/tickets/me").session(session).param("page", "3").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.page").value(3))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(37));
        verify(service).listForStudent(1001L, 3, 2);
    }

    @Test
    void invalidRangesShouldBecomeHttp400() throws Exception {
        when(service.listForStudent(1001L, 0, 10)).thenThrow(new IllegalArgumentException("参数不合法"));
        mvc.perform(get("/tickets/me").session(session).param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("参数不合法"));
    }

    @Test
    void aNonNumericPageShouldBeRejectedBeforeCallingTheService() throws Exception {
        mvc.perform(get("/tickets/me").session(session).param("page", "abc"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void processingDefaultsShouldIgnoreForgedWorkerIdentityAndReturnThePage() throws Exception {
        session.setAttribute("userId", 2001L);
        var item = new TicketDetailResponse(41L, "宿舍断网", "维修中", "302", "PROCESSING", 2001L,
                LocalDateTime.of(2026, 1, 1, 12, 0));
        when(service.listMyProcessing(2001L, 1, 10))
                .thenReturn(new TicketPageResponse(1L, 1, 10, List.of(item)));

        mvc.perform(get("/tickets/processing/me").session(session).param("workerId", "2002"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.items[0].id").value(41))
                .andExpect(jsonPath("$.items[0].status").value("PROCESSING"))
                .andExpect(jsonPath("$.items[0].assigneeId").value(2001))
                .andExpect(jsonPath("$.items[0].studentId").doesNotExist());
        verify(service).listMyProcessing(2001L, 1, 10);
        verifyNoMoreInteractions(service);
    }

    @Test
    void processingEmptyPageShouldKeepTotalAndExplicitPageParameters() throws Exception {
        session.setAttribute("userId", 2001L);
        when(service.listMyProcessing(2001L, 4, 10))
                .thenReturn(new TicketPageResponse(23L, 4, 10, List.of()));

        mvc.perform(get("/tickets/processing/me").session(session)
                        .param("page", "4").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"total\":23,\"page\":4,\"size\":10,\"items\":[]}"));
        verify(service).listMyProcessing(2001L, 4, 10);
    }

    @Test
    void processingWithoutLoginShouldReturn401() throws Exception {
        when(service.listMyProcessing(null, 1, 10)).thenThrow(new UnauthorizedException("请先登录"));

        mvc.perform(get("/tickets/processing/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("请先登录"));
        verify(service).listMyProcessing(null, 1, 10);
    }

    @Test
    void processingForAStudentShouldReturn403() throws Exception {
        when(service.listMyProcessing(1001L, 1, 10))
                .thenThrow(new TicketForbiddenException("只有工作人员才能操作"));

        mvc.perform(get("/tickets/processing/me").session(session))
                .andExpect(status().isForbidden());
        verify(service).listMyProcessing(1001L, 1, 10);
    }

    @Test
    void processingInvalidRangeShouldReturn400() throws Exception {
        session.setAttribute("userId", 2001L);
        when(service.listMyProcessing(2001L, 0, 10))
                .thenThrow(new IllegalArgumentException("参数不合法"));

        mvc.perform(get("/tickets/processing/me").session(session).param("page", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void processingNonNumericPageShouldNotReachTheService() throws Exception {
        mvc.perform(get("/tickets/processing/me").session(session).param("page", "abc"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
