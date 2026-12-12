package campushelp.user;

import campushelp.exception.TicketForbiddenException;
import campushelp.exception.UnauthorizedException;
import campushelp.persistence.AppUserRow;
import campushelp.persistence.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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

        // 账号不存在与密码错误返回同一句话，避免暴露哪些账号真实存在。
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new UnauthorizedException("账号或密码错误");
        }

        return user;
    }

    /**
     * 校验登录态并取出用户，不判断角色。
     * 供"参与者可见"这类与角色无关的权限规则复用。
     */
    public AppUserRow requireUser(Long currentUserId) {
        if (currentUserId == null) {
            throw new UnauthorizedException("请先登录");
        }

        AppUserRow user = userMapper.findById(currentUserId);

        if (user == null) {
            throw new UnauthorizedException("用户不存在，请重新登录");
        }

        return user;
    }

    public void requireStudent(Long currentUserId) {
        if (requireUser(currentUserId).getRole() != Role.STUDENT) {
            throw new TicketForbiddenException("只有学生才能提交工单");
        }
    }

    public void requireWorker(Long currentUserId) {
        if (requireUser(currentUserId).getRole() != Role.WORKER) {
            throw new TicketForbiddenException("只有工作人员才能操作");
        }
    }

    /**
     * 批量把用户编号翻译成账号，用于操作日志显示操作人。
     * 一次查询取代"每条日志查一次用户"，是消除 N+1 的关键入口。
     */
    public Map<Long, String> findAccountsByIds(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }

        return userMapper.findByIds(userIds).stream()
                .collect(Collectors.toMap(AppUserRow::getId, AppUserRow::getAccount));
    }
}
