import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class JdbcDatabase {

    public record Doctor(
        int id,
        String name,
        String specialization,
        String availableTime
    ) {}

    public record TableData(
        String name,
        List<String> columns,
        List<Map<String, String>> rows
    ) {}

    private final String url;
    private final String username;
    private final String password;
    private final Path schemaPath;

    public JdbcDatabase(
        String url,
        String username,
        String password,
        Path schemaPath
    ) {
        this.url = url;
        this.username = username;
        this.password = password;
        this.schemaPath = schemaPath;
    }

    public void initialize() throws IOException, SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL JDBC driver not found", e);
        }

        String schema = Files.readString(schemaPath, StandardCharsets.UTF_8);

        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {
            for (String sql : schema.split(";")) {
                String command = sql.trim();
                if (!command.isEmpty()) {
                    statement.executeUpdate(command);
                }
            }
        }
    }

    public boolean authenticate(String username, String password)
            throws SQLException {
        String sql = """
            SELECT 1 FROM users
            WHERE username = ? AND password = ?
            """;

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setString(2, password);

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    public List<Doctor> getDoctors() throws SQLException {
        String sql = """
            SELECT id, name, specialization, available_time
            FROM doctors
            ORDER BY id
            """;

        List<Doctor> doctors = new ArrayList<>();

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                doctors.add(new Doctor(
                    result.getInt("id"),
                    result.getString("name"),
                    result.getString("specialization"),
                    result.getString("available_time")
                ));
            }
        }

        return doctors;
    }

    public List<TableData> getDatabaseTables() throws SQLException {
        List<TableData> tables = new ArrayList<>();
        String[] tableNames = {
            "users", "doctors", "patients", "appointments"
        };

        for (String tableName : tableNames) {
            tables.add(getTableData(tableName));
        }

        return tables;
    }

    private TableData getTableData(String tableName) throws SQLException {
        String sql = "SELECT * FROM " + tableName;
        List<String> columns = new ArrayList<>();
        List<Map<String, String>> rows = new ArrayList<>();

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            int columnCount = result.getMetaData().getColumnCount();

            for (int index = 1; index <= columnCount; index++) {
                columns.add(result.getMetaData().getColumnLabel(index));
            }

            while (result.next()) {
                Map<String, String> row = new LinkedHashMap<>();

                for (int index = 1; index <= columnCount; index++) {
                    String column = columns.get(index - 1);
                    String value = result.getString(index);

                    if (tableName.equals("users") && column.equals("password")) {
                        value = "********";
                    }

                    row.put(column, value);
                }

                rows.add(row);
            }
        }

        return new TableData(tableName, columns, rows);
    }

    public void insertPatient(String name, String place, String mobile)
            throws SQLException {
        String sql = """
            INSERT INTO patients (name, place, mobile)
            VALUES (?, ?, ?)
            """;

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setString(2, place);
            statement.setString(3, mobile);
            statement.executeUpdate();
        }
    }

    public void insertAppointment(String doctor, String date, String time)
            throws SQLException {
        String sql = """
            INSERT INTO appointments (doctor, appointment_date, appointment_time)
            VALUES (?, ?, ?)
            """;

        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, doctor);
            statement.setString(2, date);
            statement.setString(3, time);
            statement.executeUpdate();
        }
    }

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }
}
