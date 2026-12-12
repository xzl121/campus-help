package campushelp.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface TicketLogMapper {
    @Insert("""
        INSERT INTO ticket_log (ticket_id, operator_id, action, created_at)
        VALUES (#{ticketId}, #{operatorId}, #{action}, #{createdAt})
        """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(TicketLogRow log);

    // 一张工单最多产生 ACCEPT、START、CLOSE 三条日志，天然有上限，因此不分页。
    // created_at 为 DATETIME(6)，同微秒并列时执行计划给出的顺序不稳定，故用 id 兜底。
    @Select("""
        SELECT id, ticket_id, operator_id, action, created_at
        FROM ticket_log
        WHERE ticket_id = #{ticketId}
        ORDER BY created_at ASC, id ASC
        """)
    List<TicketLogRow> findLogsByTicketId(@Param("ticketId") Long ticketId);
}
