package campushelp;

public class Main {
    public static void main(String[] args) {
        Ticket ticket = new Ticket(
                null,
                "  宿舍断网  ",
                "连接校园网后无法打开网页",
                "三号楼302",
                1001L
        );

        System.out.println("工单编号：" + ticket.getId());
        System.out.println("标题：[" + ticket.getTitle() + "]");
        System.out.println("描述：" + ticket.getDescription());
        System.out.println("地点：" + ticket.getLocation());
        System.out.println("提交人：" + ticket.getStudentId());
        System.out.println("状态：" + ticket.getStatus());
        System.out.println("负责人：" + ticket.getAssigneeId());
        System.out.println("创建时间：" + ticket.getCreatedAt());
    }
}
