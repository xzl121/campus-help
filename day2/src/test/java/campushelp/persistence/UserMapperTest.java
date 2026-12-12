package campushelp.persistence;

import java.util.UUID;

import campushelp.user.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("mysql")
@EnabledIfSystemProperty(named = "learning.mysql.checks", matches = "true")
class UserMapperTest {
    @Autowired
    private UserMapper mapper;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    void studentAccountShouldMapIdRoleAndPasswordHash() {
        AppUserRow user = mapper.findByAccount("student01");
        assertNotNull(user);
        assertEquals(Long.valueOf(1001L), user.getId());
        assertEquals("student01", user.getAccount());
        assertEquals(Role.STUDENT, user.getRole());
        assertNotNull(user.getPasswordHash());
        assertTrue(encoder.matches("Campus123!", user.getPasswordHash()));
        assertFalse(encoder.matches("wrong-password", user.getPasswordHash()));
    }

    @Test
    void workerAccountShouldSelectTheWorkerInsteadOfTheStudent() {
        AppUserRow user = mapper.findByAccount("worker01");
        assertNotNull(user);
        assertEquals(Long.valueOf(2001L), user.getId());
        assertEquals("worker01", user.getAccount());
        assertEquals(Role.WORKER, user.getRole());
        assertNotNull(user.getPasswordHash());
        assertTrue(encoder.matches("Campus123!", user.getPasswordHash()));
    }

    @Test
    void unknownAccountShouldReturnNull() {
        String account = "absent-" + UUID.randomUUID();
        assertNull(mapper.findByAccount(account));
    }
}
