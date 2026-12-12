package campushelp.web;

import campushelp.exception.UnauthorizedException;
import campushelp.persistence.AppUserRow;
import campushelp.user.UserService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {
    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/login")
    public void login(@Valid @RequestBody LoginRequest request, HttpSession session) {
        AppUserRow user = userService.authenticate(
                request.getAccount(),
                request.getPassword()
        );

        session.setAttribute("userId", user.getId());
    }

    @GetMapping("/me")
    public Long currentUser(HttpSession session) {
        Long currentUserId = (Long) session.getAttribute("userId");

        if (currentUserId == null) {
            throw new UnauthorizedException("请先登录");
        }

        return currentUserId;
    }

    @PostMapping("/logout")
    public void logout(HttpSession session) {
        session.invalidate();
    }
}
