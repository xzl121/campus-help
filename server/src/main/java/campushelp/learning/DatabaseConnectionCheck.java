package campushelp.learning;

import campushelp.persistence.DatabaseProbeMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("mysql")
public class DatabaseConnectionCheck implements ApplicationRunner {

    private final DatabaseProbeMapper mapper;

    public DatabaseConnectionCheck(DatabaseProbeMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (mapper.ping() != 1) {
            throw new IllegalStateException("Database check returned an unexpected result");
        }
        System.out.println("Database check passed: SELECT 1 = 1");
    }
}
