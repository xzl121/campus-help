package campushelp.ticket;

/**
 * 工单状态。数据库中以枚举名存储，MyBatis 默认 EnumTypeHandler 负责双向转换。
 *
 * 迁移规则（由条件 UPDATE 在数据库侧裁定，此处只描述语义）：
 * PENDING -> ACCEPTED -> PROCESSING -> CLOSED，不可回退、不可跳步。
 *
 * 注意：TicketMapper 中的条件 UPDATE 仍以字符串字面量书写状态。
 * 这些字面量与枚举名必须保持一致，真实 MySQL 测试会在不一致时立即失败。
 */
public enum TicketStatus {
    PENDING,
    ACCEPTED,
    PROCESSING,
    CLOSED;

    public boolean isPending() {
        return this == PENDING;
    }
}
