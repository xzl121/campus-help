package campushelp.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface UserMapper {

    @Select("""
        SELECT id, account, password_hash, role
        FROM app_user
        WHERE account = #{account}
        """)
    AppUserRow findByAccount(@Param("account") String account);

    @Select("""
        SELECT id, account, password_hash, role
        FROM app_user
        WHERE id = #{id}
        """)
    AppUserRow findById(@Param("id") Long id);

    // 批量按编号取账号，供操作日志一次性翻译操作人。
    // 调用方必须保证 ids 非空：空集合会生成 IN () ，是语法错误。
    @Select("""
        <script>
        SELECT id, account, password_hash, role
        FROM app_user
        WHERE id IN
        <foreach item="id" collection="ids" open="(" separator="," close=")">#{id}</foreach>
        </script>
        """)
    List<AppUserRow> findByIds(@Param("ids") List<Long> ids);
}
