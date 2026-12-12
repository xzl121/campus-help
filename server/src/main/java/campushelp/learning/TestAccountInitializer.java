package campushelp.learning;

import java.util.List;
import java.util.Map;

import campushelp.user.Role;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("mysql")
@ConditionalOnProperty(name = "learning.seed-users", havingValue = "true")
public class TestAccountInitializer implements ApplicationRunner {
    // 仅本地演示用的种子账号口令，与 MySQL 连接口令无关。
    // 传入 -SeedUsers 才会写入，禁止用于任何非本地环境。
    // Local demonstration fixtures only; never reuse this password outside a sandbox.
    private static final String LEARNING_PASSWORD = "Campus123!";

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;

    public TestAccountInitializer(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String engine = jdbc.queryForObject("""
                SELECT ENGINE FROM information_schema.TABLES
                WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='app_user'
                """, String.class);
        if (!"InnoDB".equals(engine)) {
            throw new IllegalStateException("app_user must use InnoDB");
        }

        List<SeedUser> users = List.of(
                new SeedUser(1001L, "student01", Role.STUDENT),
                new SeedUser(1002L, "student02", Role.STUDENT),
                new SeedUser(2001L, "worker01", Role.WORKER),
                new SeedUser(2002L, "worker02", Role.WORKER));

        int created = 0;
        for (SeedUser user : users) {
            List<Map<String, Object>> existing = jdbc.queryForList("""
                    SELECT id, account, password_hash, role FROM app_user
                    WHERE id=? OR account=?
                    """, user.id(), user.account());

            if (existing.isEmpty()) {
                int rows = jdbc.update("""
                        INSERT INTO app_user (id, account, password_hash, role)
                        VALUES (?, ?, ?, ?)
                        """, user.id(), user.account(), encoder.encode(LEARNING_PASSWORD), user.role().name());
                if (rows != 1) {
                    throw new IllegalStateException("Test account insertion failed");
                }
                created++;
            } else {
                if (existing.size() != 1) {
                    throw new IllegalStateException("Test account ID or account conflicts with existing records; nothing overwritten");
                }
                Map<String, Object> row = existing.getFirst();
                if (((Number) row.get("id")).longValue() != user.id()
                        || !user.account().equals(row.get("account"))
                        || !user.role().name().equals(row.get("role"))
                        || !encoder.matches(LEARNING_PASSWORD, (String) row.get("password_hash"))) {
                    throw new IllegalStateException("Test account conflicts with an existing record; nothing overwritten");
                }
            }

            String storedHash = jdbc.queryForObject(
                    "SELECT password_hash FROM app_user WHERE id=?", String.class, user.id());
            if (LEARNING_PASSWORD.equals(storedHash)
                    || !encoder.matches(LEARNING_PASSWORD, storedHash)
                    || encoder.matches("definitely-wrong-password", storedHash)) {
                throw new IllegalStateException("Stored password verification failed");
            }
            System.out.println("TEST_ACCOUNT_VERIFIED=" + user.account()
                    + " id=" + user.id() + " role=" + user.role());
        }

        System.out.println("TEST_ACCOUNTS_CREATED=" + created);
        System.out.println("TEST_ACCOUNTS_VERIFIED=" + users.size());
    }

    private record SeedUser(long id, String account, Role role) { }
}
