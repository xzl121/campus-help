import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

// Explicit schema setup utility. Credentials are loaded locally and never printed.
public class CreateAppUserTable {
    public static void main(String[] args) throws Exception {
        Properties config = new Properties();
        try (var input = Files.newInputStream(Path.of(args[0]))) {
            config.load(input);
        }

        try (Connection connection = DriverManager.getConnection(
                config.getProperty("spring.datasource.url"),
                config.getProperty("spring.datasource.username"),
                config.getProperty("spring.datasource.password"));
             Statement statement = connection.createStatement()) {
            try (ResultSet database = statement.executeQuery("SELECT DATABASE()")) {
                if (!database.next() || !"campus_help".equals(database.getString(1))) {
                    throw new IllegalStateException("Expected the campus_help database; no DDL was executed.");
                }
            }

            boolean exists;
            try (ResultSet tables = connection.getMetaData().getTables(
                    "campus_help", null, "app_user", new String[] {"TABLE"})) {
                exists = tables.next();
            }
            if (!exists) {
                // This controlled script contains only USE and a simple CREATE TABLE.
                for (String sql : Files.readString(Path.of(args[1])).split(";")) {
                    if (!sql.isBlank()) {
                        statement.execute(sql);
                    }
                }
            }
            System.out.println("TABLE_STATUS=" + (exists ? "EXISTING_UNCHANGED" : "CREATED"));

            try (ResultSet columns = statement.executeQuery("SHOW COLUMNS FROM campus_help.app_user")) {
                while (columns.next()) {
                    System.out.printf("COLUMN %s type=%s nullable=%s key=%s extra=%s%n",
                            columns.getString("Field"), columns.getString("Type"),
                            columns.getString("Null"), columns.getString("Key"), columns.getString("Extra"));
                }
            }
            try (ResultSet indexes = statement.executeQuery("SHOW INDEX FROM campus_help.app_user")) {
                while (indexes.next()) {
                    System.out.printf("INDEX %s column=%s non_unique=%s sequence=%s%n",
                            indexes.getString("Key_name"), indexes.getString("Column_name"),
                            indexes.getString("Non_unique"), indexes.getString("Seq_in_index"));
                }
            }
            try (ResultSet table = statement.executeQuery("""
                    SELECT ENGINE, TABLE_COLLATION FROM information_schema.TABLES
                    WHERE TABLE_SCHEMA='campus_help' AND TABLE_NAME='app_user'
                    """)) {
                if (table.next()) {
                    System.out.println("ENGINE=" + table.getString(1));
                    System.out.println("COLLATION=" + table.getString(2));
                }
            }
        } catch (SQLException failure) {
            System.err.println("DATABASE_ERROR SQLState=" + failure.getSQLState()
                    + " code=" + failure.getErrorCode());
            System.exit(1);
        }
    }
}
