import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

// Explicit learning schema setup. Never prints local connection credentials.
public class CreateTicketLogTable {
    public static void main(String[] args) throws Exception {
        Properties config = new Properties();
        try (var input = Files.newInputStream(Path.of(args[0]))) {
            config.load(input);
        }
        try (var connection = DriverManager.getConnection(
                config.getProperty("spring.datasource.url"),
                config.getProperty("spring.datasource.username"),
                config.getProperty("spring.datasource.password"));
             var statement = connection.createStatement()) {
            if (!"campus_help".equals(connection.getCatalog())) {
                throw new IllegalStateException("Expected campus_help; no DDL was executed.");
            }
            boolean exists;
            try (var tables = connection.getMetaData().getTables(
                    "campus_help", null, "ticket_log", new String[] {"TABLE"})) {
                exists = tables.next();
            }
            if (!exists) {
                for (String sql : Files.readString(Path.of(args[1])).split(";")) {
                    if (!sql.isBlank()) { statement.execute(sql); }
                }
            }
            Set<String> columns = new HashSet<>();
            try (var result = statement.executeQuery("SHOW COLUMNS FROM ticket_log")) {
                while (result.next()) {
                    columns.add(result.getString("Field"));
                    System.out.println("COLUMN=" + result.getString("Field"));
                }
            }
            if (!columns.equals(Set.of("id", "ticket_id", "operator_id", "action", "created_at"))) {
                throw new IllegalStateException("Unexpected ticket_log schema; existing table was not altered.");
            }
            try (var result = statement.executeQuery("""
                    SELECT ENGINE FROM information_schema.TABLES
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ticket_log'
                    """)) {
                if (!result.next() || !"InnoDB".equals(result.getString(1))) {
                    throw new IllegalStateException("ticket_log must use InnoDB for rollback.");
                }
            }
            System.out.println("TABLE_STATUS=" + (exists ? "EXISTING_UNCHANGED" : "CREATED"));
            System.out.println("ENGINE=InnoDB");
        } catch (SQLException failure) {
            System.err.println("DATABASE_ERROR SQLState=" + failure.getSQLState()
                    + " code=" + failure.getErrorCode());
            System.exit(1);
        }
    }
}
