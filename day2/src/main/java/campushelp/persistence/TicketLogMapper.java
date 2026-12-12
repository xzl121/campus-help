package campushelp.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

@Mapper
public interface TicketLogMapper {
    @Insert("""
        INSERT INTO ticket_log (ticket_id, operator_id, action, created_at)
        VALUES (#{ticketId}, #{operatorId}, #{action}, #{createdAt})
        """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(TicketLogRow log);
}
