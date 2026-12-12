package campushelp;

import java.time.LocalDateTime;

public class Ticket {

    private Long id;
    private String title;
    private String description;
    private String location;
    private Long studentId;
    private TicketStatus status;
    private Long assigneeId;
    private LocalDateTime createdAt;

    public Ticket(Long id, String title, String description,
                  String location, Long studentId) {

        // 先校验，再设置字段
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("标题不能为空");
        }

        if (title.length() > 50) {
            throw new IllegalArgumentException("标题不能超过50个字符");
        }

        this.id = id;
        this.title = title.trim();
        this.description = description;
        this.location = location;
        this.studentId = studentId;

        this.status = TicketStatus.PENDING;
        this.assigneeId = null;
        this.createdAt = LocalDateTime.now();
    }
    public void accept(Long workerId) {
        // 1. 编号为 null 或小于等于 0，抛 IllegalArgumentException
        if(workerId == null || workerId <= 0) throw new IllegalArgumentException("工作人员编号必须为正数");
        // 2. 状态不是 PENDING，抛 IllegalStateException
        if(this.status != TicketStatus.PENDING) throw new IllegalStateException("只有待接单工单才能接单");
        // 3. 保存负责人编号
        this.assigneeId = workerId;
        // 4. 状态改为 ACCEPTED
        this.status = TicketStatus.ACCEPTED;
    }
    public void startProcessing(Long workerId) {
        if(workerId ==null || workerId <= 0) throw new IllegalArgumentException("工作人员编号必须为正数");
        if(this.status != TicketStatus.ACCEPTED) throw new IllegalStateException("只有已接单工单才能开始处理");
        if (!workerId.equals(this.assigneeId)) {
            throw new IllegalStateException("只有负责人才能开始处理");
        }
        this.status = TicketStatus.PROCESSING;
    }
    public void close(Long workerId) {
        if(workerId ==null || workerId <= 0) throw new IllegalArgumentException("工作人员编号必须为正数");
        if(this.status != TicketStatus.PROCESSING) throw new IllegalStateException("只有处理中的工单才能关闭");
        if (!workerId.equals(this.assigneeId)) {
            throw new IllegalStateException("只有负责人才能关闭工单");
        }
        this.status = TicketStatus.CLOSED;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getLocation() {
        return location;
    }

    public Long getStudentId() {
        return studentId;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Long getAssigneeId() {
        return assigneeId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
