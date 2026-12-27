
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;

public class Main {

    static final int PORT = 8081;
    static final JdbcDatabase DATABASE = new JdbcDatabase(
        "jdbc:mysql://localhost:3306/appointments"
            + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
        System.getenv().getOrDefault("MYSQL_USER", "root"),
        System.getenv("MYSQL_PASSWORD"),
        Paths.get("database.sql")
    );

    static String readFile(String file) throws IOException {
        return Files.readString(Paths.get(file), StandardCharsets.UTF_8);
    }

    static void send(HttpExchange ex, String content,
                     String type) throws IOException {
        byte[] data = content.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type + "; charset=UTF-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(data);
        }
    }

    static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }

    static Map<String, String> parseForm(HttpExchange ex)
            throws IOException {
        String body = new String(
            ex.getRequestBody().readAllBytes(),
            StandardCharsets.UTF_8
        );

        Map<String, String> values = new HashMap<>();

        for (String part : body.split("&")) {
            String[] pair = part.split("=", 2);

            if (pair.length == 2) {
                values.put(
                    URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                    URLDecoder.decode(pair[1], StandardCharsets.UTF_8)
                );
            }
        }

        return values;
    }

    static void page(HttpExchange ex, String file) throws IOException {
        send(ex, readFile(file), "text/html");
    }

    public static void main(String[] args) throws Exception {

        DATABASE.initialize();

        HttpServer server = HttpServer.create(
            new InetSocketAddress(PORT), 0
        );

        server.createContext("/style.css", ex -> {
            try {
                send(ex, readFile("style.css"), "text/css");
            } catch (Exception e) {
                send(ex, "Stylesheet error", "text/plain");
            }
        });

        server.createContext("/", ex -> {
            try {
                page(ex, "index.html");
            } catch (Exception e) {
                send(ex, "Home page error: " + e.getMessage(), "text/plain");
            }
        });

        server.createContext("/login", ex -> {
            try {
                if (ex.getRequestMethod().equals("POST")) {
                    Map<String, String> form = parseForm(ex);

                    if (DATABASE.authenticate(
                        form.getOrDefault("username", "").trim(),
                        form.getOrDefault("password", "").trim()
                    )) {
                        ex.getResponseHeaders().set(
                            "Location", "/patient"
                        );
                        ex.sendResponseHeaders(303, -1);
                        ex.close();
                    } else {
                        send(ex, "Invalid login. <a href='/login'>Try again</a>",
                             "text/html");
                    }
                } else {
                    page(ex, "login.html");
                }
            } catch (SQLException e) {
                send(ex, "Database error: " + e.getMessage(), "text/plain");
            } catch (Exception e) {
                send(ex, "Login error", "text/plain");
            }
        });

        server.createContext("/patient", ex -> {
            try {
                if (ex.getRequestMethod().equals("POST")) {
                    Map<String, String> form = parseForm(ex);

                    String name = form.getOrDefault("name", "").trim();
                    String place = form.getOrDefault("place", "").trim();
                    String mobile = form.getOrDefault("mobile", "").trim();

                    if (name.isEmpty() || place.isEmpty()
                        || !mobile.matches("[0-9]{10}")) {
                        send(ex, "Invalid details. <a href='/patient'>Go back</a>",
                             "text/html");
                        return;
                    }

                    DATABASE.insertPatient(name, place, mobile);

                    ex.getResponseHeaders().set("Location", "/doctor");
                    ex.sendResponseHeaders(303, -1);
                    ex.close();

                } else {
                    page(ex, "patient.html");
                }
            } catch (SQLException e) {
                send(ex, "Database error: " + e.getMessage(), "text/plain");
            } catch (Exception e) {
                send(ex, "Patient error", "text/plain");
            }
        });

        server.createContext("/doctor", ex -> {
            try {
                String template = readFile("doctor.html");
                StringBuilder cards = new StringBuilder();
                StringBuilder options = new StringBuilder();

                for (JdbcDatabase.Doctor doctor : DATABASE.getDoctors()) {
                    String name = escapeHtml(doctor.name());
                    String specialization = escapeHtml(doctor.specialization());
                    String availableTime = escapeHtml(doctor.availableTime());

                    cards.append("""
                        <div class="doctor-card">
                            <h2>%s</h2>
                            <p>Specialization: %s</p>
                            <p>Available Time: %s</p>
                        </div>
                        """.formatted(name, specialization, availableTime));

                    options.append(
                        "<option>%s</option>".formatted(name)
                    );
                }

                String doctorPage = template
                    .replace("{{DOCTOR_CARDS}}", cards.toString())
                    .replace("{{DOCTOR_OPTIONS}}", options.toString());

                send(ex, doctorPage, "text/html");
            } catch (SQLException e) {
                send(ex, "Database error: " + e.getMessage(), "text/plain");
            } catch (Exception e) {
                send(ex, "Doctor page error", "text/plain");
            }
        });

        server.createContext("/databases", ex -> {
            try {
                String template = readFile("database.html");
                StringBuilder content = new StringBuilder();

                for (JdbcDatabase.TableData table : DATABASE.getDatabaseTables()) {
                    content.append("<section class=\"database-table\">");
                    content.append("<h2>")
                        .append(escapeHtml(table.name()))
                        .append("</h2>");
                    content.append("<table><thead><tr>");

                    for (String column : table.columns()) {
                        content.append("<th>")
                            .append(escapeHtml(column))
                            .append("</th>");
                    }

                    content.append("</tr></thead><tbody>");

                    for (Map<String, String> row : table.rows()) {
                        content.append("<tr>");

                        for (String column : table.columns()) {
                            String value = row.get(column);
                            content.append("<td>")
                                .append(escapeHtml(value == null ? "" : value))
                                .append("</td>");
                        }

                        content.append("</tr>");
                    }

                    content.append("</tbody></table></section>");
                }

                send(
                    ex,
                    template.replace("{{DATABASE_CONTENT}}", content.toString()),
                    "text/html"
                );
            } catch (SQLException e) {
                send(ex, "Database error: " + e.getMessage(), "text/plain");
            } catch (Exception e) {
                send(ex, "Database page error", "text/plain");
            }
        });

        server.createContext("/appointment", ex -> {
            try {
                if (!ex.getRequestMethod().equals("POST")) {
                    ex.sendResponseHeaders(405, -1);
                    ex.close();
                    return;
                }

                Map<String, String> form = parseForm(ex);
                String doctor = form.getOrDefault("doctor", "").trim();
                String date = form.getOrDefault("date", "").trim();
                String time = form.getOrDefault("time", "").trim();

                if (doctor.isEmpty() || date.isEmpty() || time.isEmpty()) {
                    send(ex, "Please complete all appointment fields.",
                         "text/plain");
                    return;
                }

                DATABASE.insertAppointment(doctor, date, time);

                String confirmation = """
                    <!DOCTYPE html>
                    <html>
                    <head>
                        <title>Appointment Confirmed</title>
                        <link rel="stylesheet" href="/style.css">
                    </head>
                    <body>
                        <div class="container">
                            <h1>Appointment Confirmed</h1>
                            <div class="confirmation">
                                <p><strong>Doctor:</strong> %s</p>
                                <p><strong>Date:</strong> %s</p>
                                <p><strong>Time:</strong> %s</p>
                            </div>
                            <a class="btn" href="/databases">View Database Records</a>
                            <a class="btn" href="/">Back to Home</a>
                        </div>
                    </body>
                    </html>
                    """.formatted(
                        escapeHtml(doctor),
                        escapeHtml(date),
                        escapeHtml(time)
                    );

                send(ex, confirmation, "text/html");
            } catch (SQLException e) {
                send(ex, "Database error: " + e.getMessage(), "text/plain");
            } catch (Exception e) {
                send(ex, "Appointment error", "text/plain");
            }
        });

        server.start();

        System.out.println("Doctor Appointment Scheduler Started!");
        System.out.println("Open http://localhost:8081");
    }
}
