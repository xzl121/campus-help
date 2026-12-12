package campushelp.user;

import campushelp.exception.TicketForbiddenException;
import campushelp.exception.UnauthorizedException;
import campushelp.persistence.AppUserRow;
import campushelp.persistence.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public AppUserRow authenticate(String account, String rawPassword) {
        AppUserRow user = userMapper.findByAccount(account);

        if (user == null) {
            throw new UnauthorizedException("账号或密码错误");
        }

        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new UnauthorizedException("账号或密码错误");
        }

        return user;
    }

    public void requireStudent(Long currentUserId) {
        if (currentUserId == null) {
            throw new UnauthorizedException("请先登录");
        }

        AppUserRow user = userMapper.findById(currentUserId);

        if (user == null) {
            throw new UnauthorizedException("用户不存在，请重新登录");
        }

        // 当前用户不是学生时，拒绝操作。
        if (user.getRole() != Role.STUDENT) {
            throw new TicketForbiddenException("只有学生才能提交工单");
        }
    }

    public void requireWorker(Long currentUserId) {
        if (currentUserId == null) {
            throw new UnauthorizedException("请先登录");
        }

        AppUserRow user = userMapper.findById(currentUserId);

        if (user == null) {
            throw new UnauthorizedException("用户不存在，请重新登录");
        }

        if (user.getRole() != Role.WORKER) {
            throw new TicketForbiddenException("只有工作人员才能操作");
        }
    }
}
