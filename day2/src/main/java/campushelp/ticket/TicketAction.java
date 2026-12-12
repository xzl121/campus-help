package campushelp.ticket;

/**
 * 操作日志的动作类型。注意与状态区分：ACCEPT 是动作，ACCEPTED 是状态。
 */
public enum TicketAction {
    ACCEPT,
    START,
    CLOSE
}
