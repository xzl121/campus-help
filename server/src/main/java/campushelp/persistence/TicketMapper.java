package campushelp.persistence;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface TicketMapper {


    @Insert("""
    INSERT INTO ticket (
        title, description, location,
        student_id, status, assignee_id, created_at
    )
    VALUES (
        #{title}, #{description}, #{location},
        #{studentId}, #{status},#{assigneeId}, #{createdAt}
    )
    """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(TicketRow ticket);

    @Select("""
        SELECT id, title, description, location,
               student_id, status, assignee_id, created_at
        FROM ticket
        WHERE id = #{id}
        """)
    TicketRow findById(@Param("id") Long id);

    @Select("""
        SELECT id, title, description, location,
               student_id, status, assignee_id, created_at
        FROM ticket
        WHERE student_id = #{studentId}
        ORDER BY created_at DESC, id DESC
        LIMIT #{size} OFFSET #{offset}
        """)
    List<TicketRow> findByStudentId(@Param("studentId") Long studentId,
                                  @Param("offset") long offset,
                                  @Param("size") int size);

    @Select("""
        SELECT COUNT(*)
        FROM ticket
        WHERE student_id = #{studentId}
        """)
    long countByStudentId(@Param("studentId") Long studentId);

    @Select("""
        SELECT id, title, description, location,
               student_id, status, assignee_id, created_at
        FROM ticket
        WHERE assignee_id = #{workerId}
          AND status = 'PROCESSING'
        ORDER BY created_at DESC, id DESC
        LIMIT #{size} OFFSET #{offset}
        """)
    List<TicketRow> findProcessingByWorkerId(@Param("workerId") Long workerId,
                                            @Param("offset") long offset,
                                            @Param("size") int size);

    @Select("""
        SELECT COUNT(*)
        FROM ticket
        WHERE assignee_id = #{workerId}
          AND status = 'PROCESSING'
        """)
    long countProcessingByWorkerId(@Param("workerId") Long workerId);

    // 待接单列表是"先来先服务"，按创建时间升序，与学生列表的降序相反。
    // 方向写反不会报错，只会让最早的工单永远排在最后。
    @Select("""
        SELECT id, title, description, location,
               student_id, status, assignee_id, created_at
        FROM ticket
        WHERE status = 'PENDING'
        ORDER BY created_at ASC, id ASC
        LIMIT #{size} OFFSET #{offset}
        """)
    List<TicketRow> findPendingPage(@Param("offset") long offset,
                                    @Param("size") int size);

    @Select("""
        SELECT COUNT(*)
        FROM ticket
        WHERE status = 'PENDING'
        """)
    long countPending();

    @Update("""
        UPDATE ticket
        SET status = 'ACCEPTED', assignee_id = #{workerId}
        WHERE id = #{ticketId} AND status = 'PENDING'
        """)
    int acceptIfPending(@Param("ticketId") Long ticketId,
                        @Param("workerId") Long workerId);

    @Update("""
        UPDATE ticket
        SET status = 'PROCESSING'
        WHERE id = #{ticketId}
          AND status = 'ACCEPTED'
          AND assignee_id = #{workerId}
        """)
    int startIfAccepted(@Param("ticketId") Long ticketId,
                        @Param("workerId") Long workerId);

    @Update("""
        UPDATE ticket
        SET status = 'CLOSED'
        WHERE id = #{ticketId}
          AND status = 'PROCESSING'
          AND assignee_id = #{workerId}
        """)
    int closeIfProcessing(@Param("ticketId") Long ticketId,
                          @Param("workerId") Long workerId);
}


