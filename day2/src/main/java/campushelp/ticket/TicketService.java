package campushelp.ticket;

import campushelp.exception.TicketForbiddenException;
import campushelp.exception.TicketNotFoundException;
import campushelp.exception.TicketStateException;
import campushelp.persistence.AppUserRow;
import campushelp.persistence.TicketLogMapper;
import campushelp.persistence.TicketLogRow;
import campushelp.persistence.TicketMapper;
import campushelp.persistence.TicketRow;
import campushelp.user.Role;
import campushelp.user.UserService;
import campushelp.web.TicketDetailResponse;
import campushelp.web.TicketPageResponse;
import campushelp.web.TicketTimelineResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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
        ticket.setStatus(TicketStatus.PENDING);
        ticket.setAssigneeId(null);
        ticket.setCreatedAt(LocalDateTime.now());

        ticketMapper.insert(ticket);
        logger.info("工单创建成功: ticketId={}, studentId={}", ticket.getId(), currentUserId);
        return ticket.getId();
    }

    /**
     * 工单详情，按"参与者可见"规则判权。
     * 方法名不再绑定角色：学生与工作人员走同一套规则。
     */
    public TicketDetailResponse getDetail(Long ticketId, Long currentUserId) {
        return toDetailResponse(loadVisibleTicket(ticketId, currentUserId));
    }

    /**
     * 工单时间线：工单详情 + 全部操作日志，日志按发生顺序排列。
     * 操作人账号通过一次批量查询补齐，避免每条日志查一次用户（N+1）。
     */
    @Transactional(readOnly = true)
    public TicketTimelineResponse getTimeline(Long ticketId, Long currentUserId) {
        TicketRow ticket = loadVisibleTicket(ticketId, currentUserId);
        List<TicketLogRow> entries = ticketLogMapper.findLogsByTicketId(ticketId);
        Map<Long, String> operatorAccounts = loadOperatorAccounts(entries);

        List<TicketTimelineResponse.LogItem> items = new ArrayList<>(entries.size());
        for (TicketLogRow entry : entries) {
            items.add(new TicketTimelineResponse.LogItem(
                    entry.getId(),
                    entry.getOperatorId(),
                    operatorAccounts.get(entry.getOperatorId()),
                    entry.getAction().name(),
                    entry.getCreatedAt()
            ));
        }

        return new TicketTimelineResponse(toDetailResponse(ticket), items);
    }

    @Transactional(readOnly = true)
    public TicketPageResponse listForStudent(Long currentUserId, int page, int size) {
        userService.requireStudent(currentUserId);
        long offset = calculateOffset(page, size);
        long total = ticketMapper.countByStudentId(currentUserId);

        List<TicketRow> tickets = ticketMapper.findByStudentId(currentUserId, offset, size);
        return new TicketPageResponse(total, page, size, toDetailResponses(tickets));
    }

    @Transactional(readOnly = true)
    public TicketPageResponse listMyProcessing(Long currentUserId, int page, int size) {
        userService.requireWorker(currentUserId);
        long offset = calculateOffset(page, size);
        long total = ticketMapper.countProcessingByWorkerId(currentUserId);

        List<TicketRow> tickets =
                ticketMapper.findProcessingByWorkerId(currentUserId, offset, size);
        return new TicketPageResponse(total, page, size, toDetailResponses(tickets));
    }

    @Transactional(readOnly = true)
    public TicketPageResponse listPendingForWorker(Long currentUserId, int page, int size) {
        userService.requireWorker(currentUserId);
        long offset = calculateOffset(page, size);
        long total = ticketMapper.countPending();

        List<TicketRow> tickets = ticketMapper.findPendingPage(offset, size);
        return new TicketPageResponse(total, page, size, toDetailResponses(tickets));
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

        writeLog(ticketId, currentUserId, TicketAction.ACCEPT);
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
            logger.warn("开始处理失败，状态不满足: ticketId={}, workerId={}",
                    ticketId, currentUserId);
            throw new TicketStateException("只有已接单的工单才能开始处理");
        }

        writeLog(ticketId, currentUserId, TicketAction.START);
        logger.info("工单进入处理中: ticketId={}, workerId={}", ticketId, currentUserId);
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
            logger.warn("关闭失败，状态不满足: ticketId={}, workerId={}",
                    ticketId, currentUserId);
            throw new TicketStateException("只有处理中的工单才能关闭");
        }

        writeLog(ticketId, currentUserId, TicketAction.CLOSE);
        logger.info("工单已关闭: ticketId={}, workerId={}", ticketId, currentUserId);
    }

    /**
     * 参与者可见：学生看本人；工作人员看本人负责的，或仍处于待接单的工单。
     * 不可见时统一抛 NotFound——区分"不存在"与"无权访问"会让已登录用户
     * 逐个试编号就能枚举出全站工单，403 只保留给角色不符。
     */
    private TicketRow loadVisibleTicket(Long ticketId, Long currentUserId) {
        AppUserRow currentUser = userService.requireUser(currentUserId);

        TicketRow ticket = ticketMapper.findById(ticketId);
        if (ticket == null) {
            throw new TicketNotFoundException("工单不存在");
        }

        if (currentUser.getRole() == Role.STUDENT) {
            if (!ticket.getStudentId().equals(currentUserId)) {
                throw new TicketNotFoundException("工单不存在");
            }
            return ticket;
        }

        if (currentUserId.equals(ticket.getAssigneeId())) {
            return ticket;
        }

        if (ticket.getStatus().isPending()) {
            return ticket;
        }

        throw new TicketNotFoundException("工单不存在");
    }

    private Map<Long, String> loadOperatorAccounts(List<TicketLogRow> entries) {
        List<Long> operatorIds = entries.stream()
                .map(TicketLogRow::getOperatorId)
                .distinct()
                .toList();

        return userService.findAccountsByIds(operatorIds);
    }

    private void writeLog(Long ticketId, Long operatorId, TicketAction action) {
        TicketLogRow entry = new TicketLogRow();
        entry.setTicketId(ticketId);
        entry.setOperatorId(operatorId);
        entry.setAction(action);
        entry.setCreatedAt(LocalDateTime.now());
        ticketLogMapper.insert(entry);
    }

    private List<TicketDetailResponse> toDetailResponses(List<TicketRow> tickets) {
        List<TicketDetailResponse> result = new ArrayList<>(tickets.size());
        for (TicketRow ticket : tickets) {
            result.add(toDetailResponse(ticket));
        }
        return result;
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
                ticket.getStatus().name(),
                ticket.getAssigneeId(),
                ticket.getCreatedAt()
        );
    }
}
