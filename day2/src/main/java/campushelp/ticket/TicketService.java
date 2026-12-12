package campushelp.ticket;

import campushelp.exception.TicketForbiddenException;
import campushelp.exception.TicketNotFoundException;
import campushelp.exception.TicketStateException;
import campushelp.persistence.TicketMapper;
import campushelp.persistence.TicketLogMapper;
import campushelp.persistence.TicketLogRow;
import campushelp.persistence.TicketRow;
import campushelp.user.UserService;
import campushelp.web.TicketDetailResponse;
import campushelp.web.TicketPageResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class TicketService {
    private static final Logger logger = LoggerFactory.getLogger(TicketService.class);

    private final TicketMapper ticketMapper;
    private final UserService userService;
    private final TicketLogMapper ticketLogMapper;

    public TicketService(TicketMapper ticketMapper, UserService userService,
                         TicketLogMapper ticketLogMapper) {
        this.ticketMapper = ticketMapper;
        this.userService = userService;
        this.ticketLogMapper = ticketLogMapper;
    }

    public Long createTicket(String title, String description,
                             String location, Long currentUserId) {
        userService.requireStudent(currentUserId);

        TicketRow ticket = new TicketRow();
        ticket.setTitle(title);
        ticket.setDescription(description);
        ticket.setLocation(location);
        ticket.setStudentId(currentUserId);
        ticket.setStatus("PENDING");
        ticket.setAssigneeId(null);
        ticket.setCreatedAt(LocalDateTime.now());

        ticketMapper.insert(ticket);
        return ticket.getId();
    }

    public TicketDetailResponse getDetailForStudent(Long ticketId, Long currentUserId) {
        userService.requireStudent(currentUserId);

        TicketRow ticket = ticketMapper.findById(ticketId);
        if (ticket == null) {
            throw new TicketNotFoundException("工单不存在");
        }

        if (!ticket.getStudentId().equals(currentUserId)) {
            throw new TicketForbiddenException("只能查看自己的工单");
        }

        return toDetailResponse(ticket);
    }

    @Transactional(readOnly = true)
    public TicketPageResponse listForStudent(Long currentUserId, int page, int size) {
        userService.requireStudent(currentUserId);
        long offset = calculateOffset(page, size);
        long total = ticketMapper.countByStudentId(currentUserId);

        List<TicketRow> tickets = ticketMapper.findByStudentId(currentUserId, offset, size);
        List<TicketDetailResponse> result = new ArrayList<>();

        for (TicketRow ticket : tickets) {
            TicketDetailResponse response = toDetailResponse(ticket);
            result.add(response);
        }

        return new TicketPageResponse(total, page, size, result);
    }

    @Transactional(readOnly = true)
    public TicketPageResponse listMyProcessing(Long currentUserId, int page, int size) {
        userService.requireWorker(currentUserId);
        long offset = calculateOffset(page, size);
        long total = ticketMapper.countProcessingByWorkerId(currentUserId);

        List<TicketRow> tickets =
                ticketMapper.findProcessingByWorkerId(currentUserId, offset, size);
        List<TicketDetailResponse> result = new ArrayList<>();

        for (TicketRow ticket : tickets) {
            result.add(toDetailResponse(ticket));
        }

        return new TicketPageResponse(total, page, size, result);
    }

    public List<TicketDetailResponse> listPendingForWorker(Long currentUserId) {
        userService.requireWorker(currentUserId);

        List<TicketRow> tickets = ticketMapper.findPending();
        List<TicketDetailResponse> result = new ArrayList<>();

        for (TicketRow ticket : tickets) {
            TicketDetailResponse response = toDetailResponse(ticket);
            result.add(response);
        }

        return result;
    }

    @Transactional
    public void acceptTicket(Long ticketId, Long currentUserId) {
        logger.debug("接单请求: ticketId={}, workerId={}", ticketId, currentUserId);
        userService.requireWorker(currentUserId);

        TicketRow ticket = ticketMapper.findById(ticketId);
        if (ticket == null) {
            throw new TicketNotFoundException("工单不存在");
        }

        int rows = ticketMapper.acceptIfPending(ticketId, currentUserId);
        if (rows == 0) {
            logger.warn("接单失败，工单状态已被抢占: ticketId={}, workerId={}",
                    ticketId, currentUserId);
            throw new TicketStateException("工单状态已变化，无法接单");
        }

        TicketLogRow log = new TicketLogRow();
        log.setTicketId(ticketId);
        log.setOperatorId(currentUserId);
        log.setAction("ACCEPT");
        log.setCreatedAt(LocalDateTime.now());
        ticketLogMapper.insert(log);

        logger.info("工单接单成功: ticketId={}, workerId={}", ticketId, currentUserId);
    }

    @Transactional
    public void startProcessingTicket(Long ticketId, Long currentUserId) {
        userService.requireWorker(currentUserId);

        TicketRow ticket = ticketMapper.findById(ticketId);
        if (ticket == null) {
            throw new TicketNotFoundException("工单不存在");
        }

        if (!currentUserId.equals(ticket.getAssigneeId())) {
            throw new TicketForbiddenException("只有负责人才能开始处理");
        }

        int rows = ticketMapper.startIfAccepted(ticketId, currentUserId);
        if (rows == 0) {
            throw new TicketStateException("只有已接单的工单才能开始处理");
        }

        TicketLogRow log = new TicketLogRow();
        log.setTicketId(ticketId);
        log.setOperatorId(currentUserId);
        log.setAction("START");
        log.setCreatedAt(LocalDateTime.now());
        ticketLogMapper.insert(log);
    }

    @Transactional
    public void closeTicket(Long ticketId, Long currentUserId) {
        userService.requireWorker(currentUserId);

        TicketRow ticket = ticketMapper.findById(ticketId);
        if (ticket == null) {
            throw new TicketNotFoundException("工单不存在");
        }

        if (!currentUserId.equals(ticket.getAssigneeId())) {
            throw new TicketForbiddenException("只有负责人才能关闭工单");
        }

        int rows = ticketMapper.closeIfProcessing(ticketId, currentUserId);
        if (rows == 0) {
            throw new TicketStateException("只有处理中的工单才能关闭");
        }

        TicketLogRow log = new TicketLogRow();
        log.setTicketId(ticketId);
        log.setOperatorId(currentUserId);
        log.setAction("CLOSE");
        log.setCreatedAt(LocalDateTime.now());
        ticketLogMapper.insert(log);
    }
    private long calculateOffset(int page, int size) {
        if (size < 1 || size > 50 || page < 1) {
            throw new IllegalArgumentException("参数不合法");
        }
        return (long) (page - 1) * size;
    }

    private TicketDetailResponse toDetailResponse(TicketRow ticket) {
        return new TicketDetailResponse(
                ticket.getId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getLocation(),
                ticket.getStatus(),
                ticket.getAssigneeId(),
                ticket.getCreatedAt()
        );
    }
}
