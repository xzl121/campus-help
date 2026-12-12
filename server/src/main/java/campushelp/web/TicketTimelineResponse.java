package campushelp.web;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 时间线响应：工单本身 + 按发生顺序排列的操作日志。
 * LogItem 只服务于时间线，故嵌套定义，不污染 web 包。
 */
public record TicketTimelineResponse(
        TicketDetailResponse ticket,
        List<LogItem> logs
) {
    public record LogItem(
            Long id,
            Long operatorId,
            String operatorAccount,
            String action,
            LocalDateTime createdAt
    ) {
    }
}
