package campushelp.user;

import campushelp.exception.TicketForbiddenException;
import campushelp.exception.UnauthorizedException;
import campushelp.persistence.AppUserRow;
import campushelp.persistence.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceRoleTest {
    @Mock
    private UserMapper userMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    @Test
    void studentShouldBeAllowedToSubmitTickets() {
        AppUserRow student = new AppUserRow();
        student.setId(1001L);
        student.setRole(Role.STUDENT);
        when(userMapper.findById(1001L)).thenReturn(student);

        assertDoesNotThrow(() -> userService.requireStudent(1001L));
    }

    @Test
    void workerShouldBeForbiddenFromSubmittingTickets() {
        AppUserRow worker = new AppUserRow();
        worker.setId(2001L);
        worker.setRole(Role.WORKER);
        when(userMapper.findById(2001L)).thenReturn(worker);

        assertThrows(TicketForbiddenException.class,
                () -> userService.requireStudent(2001L));
    }

    @Test
    void anonymousUserShouldNotSubmitTickets() {
        assertThrows(UnauthorizedException.class,
                () -> userService.requireStudent(null));
        verifyNoInteractions(userMapper);
    }

    @Test
    void deletedUserShouldNotSubmitTickets() {
        when(userMapper.findById(9999L)).thenReturn(null);

        assertThrows(UnauthorizedException.class,
                () -> userService.requireStudent(9999L));
    }

    @Test
    void workerShouldBeAllowed() {
        AppUserRow worker = new AppUserRow();
        worker.setId(2001L);
        worker.setRole(Role.WORKER);
        when(userMapper.findById(2001L)).thenReturn(worker);

        assertDoesNotThrow(() -> userService.requireWorker(2001L));
    }

    @Test
    void studentShouldBeForbidden() {
        AppUserRow student = new AppUserRow();
        student.setId(1001L);
        student.setRole(Role.STUDENT);
        when(userMapper.findById(1001L)).thenReturn(student);

        assertThrows(TicketForbiddenException.class,
                () -> userService.requireWorker(1001L));
    }

    @Test
    void anonymousUserShouldBeUnauthorized() {
        assertThrows(UnauthorizedException.class,
                () -> userService.requireWorker(null));
        verifyNoInteractions(userMapper);
    }

    @Test
    void deletedUserShouldBeUnauthorized() {
        when(userMapper.findById(9999L)).thenReturn(null);

        assertThrows(UnauthorizedException.class,
                () -> userService.requireWorker(9999L));
    }
}
