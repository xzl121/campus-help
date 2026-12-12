import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

// Read-only by default; --create-index applies only the student pagination index.
// Connection credentials are loaded locally and never printed.
public class ExplainStudentTicketQuery {
    public static void main(String[] args) throws Exception {
        Properties config = new Properties();
        try (var input = Files.newInputStream(Path.of(args[0]))) {
            config.load(input);
        }
        long studentId = args.length > 1 ? Long.parseLong(args[1]) : 1001L;
        try (var connection = DriverManager.getConnection(
                config.getProperty("spring.datasource.url"),
                config.getProperty("spring.datasource.username"),
                config.getProperty("spring.datasource.password"))) {
            if (!"campus_help".equals(connection.getCatalog())) {
                throw new IllegalStateException("Expected campus_help.");
            }
            connection.setReadOnly(true);
            System.out.println("MYSQL_VERSION=" + connection.getMetaData().getDatabaseProductVersion());
            try (var statement = connection.createStatement()) {
                try (var rows = statement.executeQuery("SELECT COUNT(*) FROM ticket")) {
                    rows.next();
                    System.out.println("TABLE_ROWS=" + rows.getLong(1));
                }
                try (var indexes = statement.executeQuery("SHOW INDEX FROM ticket")) {
                    while (indexes.next()) {
                        System.out.printf("INDEX=%s POSITION=%s COLUMN=%s%n",
                                indexes.getString("Key_name"), indexes.getString("Seq_in_index"),
                                indexes.getString("Column_name"));
                    }
                }
            }
            explain(connection, "PAGE", """
                    EXPLAIN SELECT id, title, description, location,
                                   student_id, status, assignee_id, created_at
                    FROM ticket
                    WHERE student_id = ?
                    ORDER BY created_at DESC, id DESC
                    LIMIT 10 OFFSET 0
                    """, studentId);
            explain(connection, "COUNT", """
                    EXPLAIN SELECT COUNT(*) FROM ticket WHERE student_id = ?
                    """, studentId);
            if (args.length > 2 && "--create-index".equals(args[2])) {
                connection.setReadOnly(false);
                ensureStudentIndex(connection);
                connection.setReadOnly(true);
                explain(connection, "PAGE_AFTER", """
                        EXPLAIN SELECT id, title, description, location,
                                       student_id, status, assignee_id, created_at
                        FROM ticket WHERE student_id = ?
                        ORDER BY created_at DESC, id DESC LIMIT 10 OFFSET 0
                        """, studentId);
                explain(connection, "COUNT_AFTER",
                        "EXPLAIN SELECT COUNT(*) FROM ticket WHERE student_id = ?", studentId);
            }
        } catch (SQLException failure) {
            System.err.println("DATABASE_ERROR SQLState=" + failure.getSQLState()
                    + " code=" + failure.getErrorCode());
            System.exit(1);
        }
    }

    private static void ensureStudentIndex(Connection connection) throws SQLException {
        List<String> columns = new ArrayList<>();
        try (var statement = connection.prepareStatement("""
                SELECT COLUMN_NAME FROM information_schema.STATISTICS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ticket'
                  AND INDEX_NAME = 'idx_ticket_student_created_id'
                ORDER BY SEQ_IN_INDEX
                """); var rows = statement.executeQuery()) {
            while (rows.next()) {
                columns.add(rows.getString(1));
            }
        }
        if (!columns.isEmpty()) {
            if (!columns.equals(List.of("student_id", "created_at", "id"))) {
                throw new IllegalStateException("Existing index has unexpected columns.");
            }
            System.out.println("STUDENT_INDEX=already_present");
            return;
        }
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE INDEX idx_ticket_student_created_id
                    ON ticket (student_id, created_at, id)
                    """);
        }
        System.out.println("STUDENT_INDEX=created");
    }

    private static void explain(Connection connection, String label, String sql, long studentId)
            throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, studentId);
            try (var plan = statement.executeQuery()) {
                while (plan.next()) {
                    System.out.printf("PLAN=%s type=%s possible_keys=%s key=%s rows=%s Extra=%s%n",
                            label, plan.getString("type"), plan.getString("possible_keys"),
                            plan.getString("key"), plan.getString("rows"), plan.getString("Extra"));
                }
            }
        }
    }
}
