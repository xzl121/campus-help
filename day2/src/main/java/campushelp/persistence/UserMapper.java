package campushelp.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
}
