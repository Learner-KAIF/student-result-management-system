import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Student Result Management System
 * A small Java web application using only the Java standard library.
 * Requires JDK 17 or newer.
 */
public class StudentResult {
    private static final int PORT = resolvePort();

    private static int resolvePort() {
        String environmentPort = System.getenv("PORT");
        if (environmentPort != null && !environmentPort.isBlank()) {
            return Integer.parseInt(environmentPort);
        }
        return Integer.getInteger("app.port", 8080);
    }
    private static final Path DATA_FILE = Path.of("students.tsv");
    private static final Map<String, Student> students = new ConcurrentHashMap<>();

    public static void main(String[] args) throws IOException {
        loadStudents();

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", PORT), 0);
        server.createContext("/api/students", StudentResult::handleStudents);
        server.createContext("/", StudentResult::handleHome);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        System.out.println("Student Result Management System is running.");
        System.out.println("Open http://localhost:" + PORT + " in your browser.");
        System.out.println("Press Ctrl+C in this terminal to stop the server.");
    }

    private static void handleHome(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendText(exchange, 405, "Method not allowed");
            return;
        }
        sendText(exchange, 200, HTML_PAGE, "text/html; charset=UTF-8");
    }

    private static void handleStudents(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();

        if ("GET".equalsIgnoreCase(method)) {
            List<Student> sorted = new ArrayList<>(students.values());
            sorted.sort(Comparator.comparing(student -> student.name.toLowerCase()));
            StringBuilder json = new StringBuilder("{\"students\":[");
            for (int i = 0; i < sorted.size(); i++) {
                if (i > 0) json.append(',');
                json.append(sorted.get(i).toJson());
            }
            json.append("]}");
            sendText(exchange, 200, json.toString(), "application/json; charset=UTF-8");
            return;
        }

        if ("POST".equalsIgnoreCase(method)) {
            String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> form = parseForm(requestBody);

            String name = form.getOrDefault("name", "").trim();
            String rollNo = form.getOrDefault("rollNo", "").trim();

            if (name.isBlank() || rollNo.isBlank()) {
                sendJsonError(exchange, 400, "Please enter the student's name and roll number.");
                return;
            }
            if (name.length() > 60 || rollNo.length() > 20) {
                sendJsonError(exchange, 400, "Name or roll number is too long.");
                return;
            }

            try {
                int english = readMark(form, "english");
                int maths = readMark(form, "maths");
                int science = readMark(form, "science");
                int computer = readMark(form, "computer");
                int hindi = readMark(form, "hindi");

                Student student = new Student(name, rollNo, english, maths, science, computer, hindi);
                synchronized (students) {
                    if (students.containsKey(rollNo)) {
                        sendJsonError(exchange, 409, "That roll number already exists. Use a unique roll number.");
                        return;
                    }
                    students.put(rollNo, student);
                    saveStudents();
                }
                sendText(exchange, 201, student.toJson(), "application/json; charset=UTF-8");
            } catch (IllegalArgumentException ex) {
                sendJsonError(exchange, 400, ex.getMessage());
            } catch (IOException ex) {
                students.remove(rollNo);
                sendJsonError(exchange, 500, "Could not save the record. Please try again.");
            }
            return;
        }

        exchange.getResponseHeaders().set("Allow", "GET, POST");
        sendText(exchange, 405, "Method not allowed");
    }

    private static int readMark(Map<String, String> form, String field) {
        String value = form.getOrDefault(field, "").trim();
        try {
            int mark = Integer.parseInt(value);
            if (mark < 0 || mark > 100) {
                throw new IllegalArgumentException("Marks must be between 0 and 100.");
            }
            return mark;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Enter a whole-number mark for every subject.");
        }
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> values = new LinkedHashMap<>();
        if (body.isBlank()) return values;
        for (String pair : body.split("&")) {
            String[] parts = pair.split("=", 2);
            String key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            String value = parts.length > 1
                    ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8)
                    : "";
            values.put(key, value);
        }
        return values;
    }

    private static void sendJsonError(HttpExchange exchange, int status, String message) throws IOException {
        sendText(exchange, status, "{\"error\":\"" + jsonEscape(message) + "\"}",
                "application/json; charset=UTF-8");
    }

    private static void sendText(HttpExchange exchange, int status, String body) throws IOException {
        sendText(exchange, status, body, "text/plain; charset=UTF-8");
    }

    private static void sendText(HttpExchange exchange, int status, String body, String contentType)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    // The data file stores text fields in Base64 so tabs/newlines in names cannot break a row.
    private static String encode(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private static void loadStudents() throws IOException {
        if (!Files.exists(DATA_FILE)) return;

        for (String line : Files.readAllLines(DATA_FILE, StandardCharsets.UTF_8)) {
            if (line.isBlank()) continue;
            String[] parts = line.split("\\t", -1);
            if (parts.length != 7) continue;
            try {
                Student student = new Student(
                        decode(parts[0]), decode(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                        Integer.parseInt(parts[4]), Integer.parseInt(parts[5]),
                        Integer.parseInt(parts[6]));
                students.put(student.rollNo, student);
            } catch (IllegalArgumentException ignored) {
                // Skip a damaged row instead of stopping the whole application.
            }
        }
    }

    private static void saveStudents() throws IOException {
        StringBuilder data = new StringBuilder();
        for (Student student : students.values()) {
            data.append(encode(student.name)).append('\t')
                    .append(encode(student.rollNo)).append('\t')
                    .append(student.english).append('\t')
                    .append(student.maths).append('\t')
                    .append(student.science).append('\t')
                    .append(student.computer).append('\t')
                    .append(student.hindi).append('\n');
        }
        Files.writeString(DATA_FILE, data.toString(), StandardCharsets.UTF_8);
    }

    private static class Student {
        private final String name;
        private final String rollNo;
        private final int english;
        private final int maths;
        private final int science;
        private final int computer;
        private final int hindi;
        private final int total;
        private final double percentage;
        private final String grade;
        private final String result;

        Student(String name, String rollNo, int english, int maths, int science, int computer, int hindi) {
            this.name = name;
            this.rollNo = rollNo;
            this.english = english;
            this.maths = maths;
            this.science = science;
            this.computer = computer;
            this.hindi = hindi;
            this.total = english + maths + science + computer + hindi;
            this.percentage = total / 5.0;

            boolean passed = english >= 35 && maths >= 35 && science >= 35
                    && computer >= 35 && hindi >= 35;
            this.result = passed ? "PASS" : "FAIL";
            this.grade = !passed ? "F" : percentage >= 90 ? "A+"
                    : percentage >= 80 ? "A" : percentage >= 70 ? "B"
                    : percentage >= 60 ? "C" : percentage >= 50 ? "D" : "E";
        }

        String toJson() {
            return "{"
                    + "\"name\":\"" + jsonEscape(name) + "\","
                    + "\"rollNo\":\"" + jsonEscape(rollNo) + "\","
                    + "\"english\":" + english + ","
                    + "\"maths\":" + maths + ","
                    + "\"science\":" + science + ","
                    + "\"computer\":" + computer + ","
                    + "\"hindi\":" + hindi + ","
                    + "\"total\":" + total + ","
                    + "\"percentage\":" + String.format(java.util.Locale.US, "%.2f", percentage) + ","
                    + "\"grade\":\"" + grade + "\","
                    + "\"result\":\"" + result + "\""
                    + "}";
        }
    }

    private static final String HTML_PAGE = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <title>Student Result Management System</title>
              <style>
                :root{--navy:#142b45;--blue:#2463eb;--ink:#182230;--muted:#667085;--line:#e4e9f0;--bg:#f4f7fb;--green:#14804a;--red:#c43232}
                *{box-sizing:border-box}
                body{margin:0;background:var(--bg);font-family:Inter,Segoe UI,Arial,sans-serif;color:var(--ink)}
                .topbar{background:var(--navy);color:white;padding:22px 5vw;display:flex;align-items:center;justify-content:space-between;gap:16px}
                .brand{display:flex;align-items:center;gap:12px}.logo{width:42px;height:42px;border-radius:12px;background:#ffffff1a;display:grid;place-items:center;font-size:22px}
                h1{font-size:19px;margin:0 0 3px}.topbar p{font-size:12px;margin:0;color:#c7d3e1}.tag{font-size:11px;border:1px solid #ffffff44;border-radius:30px;padding:7px 11px;color:#e5edf7;white-space:nowrap}
                main{width:min(1120px,92vw);margin:30px auto 48px}.intro{margin-bottom:22px}.intro h2{font-size:25px;margin:0 0 7px}.intro p{color:var(--muted);margin:0;font-size:14px;line-height:1.5}
                .stats{display:grid;grid-template-columns:repeat(3,1fr);gap:14px;margin-bottom:20px}.stat,.panel{background:white;border:1px solid var(--line);border-radius:16px;box-shadow:0 5px 18px #172b4408}
                .stat{padding:17px 19px}.stat span{display:block;color:var(--muted);font-size:12px;margin-bottom:8px}.stat strong{font-size:25px;color:var(--navy)}
                .layout{display:grid;grid-template-columns:360px 1fr;gap:18px;align-items:start}.panel{padding:21px}.panel h3{font-size:16px;margin:0 0 17px}.field{margin-bottom:12px}.field label{display:block;font-size:12px;font-weight:650;margin-bottom:6px;color:#344054}.field input{width:100%;height:40px;border:1px solid #d5dce6;border-radius:9px;padding:0 11px;font-size:13px;outline:none;background:#fff}.field input:focus{border-color:var(--blue);box-shadow:0 0 0 3px #2463eb19}
                .marks-title{font-size:12px;font-weight:700;color:#344054;margin:17px 0 10px}.marks{display:grid;grid-template-columns:1fr 1fr;gap:0 10px}.button{width:100%;border:0;border-radius:9px;background:var(--blue);color:#fff;height:43px;font-weight:700;font-size:13px;cursor:pointer;margin-top:5px}.button:hover{background:#194fc4}.hint{font-size:11px;color:var(--muted);line-height:1.5;margin:10px 0 0}
                .table-head{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:14px}.table-head h3{margin:0}.search{width:190px;max-width:50%;height:37px;border:1px solid #d5dce6;border-radius:9px;padding:0 10px;font-size:12px}.table-wrap{overflow-x:auto}table{border-collapse:collapse;width:100%;min-width:580px}th{text-align:left;font-size:10px;text-transform:uppercase;letter-spacing:.04em;color:#667085;background:#f7f9fc;padding:11px 10px;border-bottom:1px solid var(--line)}td{font-size:12px;padding:13px 10px;border-bottom:1px solid #edf0f4;white-space:nowrap}tbody tr:last-child td{border-bottom:0}.muted{color:var(--muted)}.pill{display:inline-block;padding:5px 8px;border-radius:30px;font-size:10px;font-weight:750}.pass{background:#e7f6ed;color:var(--green)}.fail{background:#fdecec;color:var(--red)}.empty{text-align:center;padding:34px 14px;color:var(--muted);font-size:13px}.notice{display:none;margin-bottom:13px;border-radius:9px;padding:10px 12px;font-size:12px}.notice.ok{display:block;background:#eaf7ef;color:#17663c}.notice.error{display:block;background:#fff0f0;color:#a42b2b}.footer{text-align:center;color:#8a94a3;font-size:11px;padding:22px}
                @media(max-width:850px){.layout{grid-template-columns:1fr}.stats{gap:9px}.stat{padding:14px}.stat strong{font-size:21px}}
                @media(max-width:520px){.topbar{padding:17px 4vw}.tag{display:none}main{margin-top:22px}.intro h2{font-size:22px}.stats{grid-template-columns:1fr 1fr}.stat:last-child{grid-column:span 2}.panel{padding:16px}.table-head{align-items:flex-start;flex-direction:column}.search{max-width:none;width:100%}}
              </style>
            </head>
            <body>
              <header class="topbar">
                <div class="brand"><div class="logo">🎓</div><div><h1>Student Result Manager</h1><p>Academic records & result tracking</p></div></div>
                <div class="tag">JAVA WEB APPLICATION</div>
              </header>
              <main>
                <section class="intro"><h2>Student results</h2><p>Add student marks, calculate results automatically, and review saved academic records.</p></section>
                <section class="stats">
                  <div class="stat"><span>Total students</span><strong id="totalCount">0</strong></div>
                  <div class="stat"><span>Passed</span><strong id="passedCount">0</strong></div>
                  <div class="stat"><span>Average percentage</span><strong id="averagePercent">0.00%</strong></div>
                </section>
                <section class="layout">
                  <div class="panel">
                    <h3>Add student result</h3>
                    <div id="notice" class="notice" role="status"></div>
                    <form id="studentForm">
                      <div class="field"><label for="name">Student name</label><input id="name" name="name" maxlength="60" placeholder="e.g. Ayesha Khan" required></div>
                      <div class="field"><label for="rollNo">Roll number</label><input id="rollNo" name="rollNo" maxlength="20" placeholder="e.g. BCA-101" required></div>
                      <div class="marks-title">Marks (each subject out of 100)</div>
                      <div class="marks">
                        <div class="field"><label for="english">English</label><input id="english" name="english" type="number" min="0" max="100" placeholder="0–100" required></div>
                        <div class="field"><label for="maths">Mathematics</label><input id="maths" name="maths" type="number" min="0" max="100" placeholder="0–100" required></div>
                        <div class="field"><label for="science">Science</label><input id="science" name="science" type="number" min="0" max="100" placeholder="0–100" required></div>
                        <div class="field"><label for="computer">Computer</label><input id="computer" name="computer" type="number" min="0" max="100" placeholder="0–100" required></div>
                        <div class="field"><label for="hindi">Hindi</label><input id="hindi" name="hindi" type="number" min="0" max="100" placeholder="0–100" required></div>
                      </div>
                      <button class="button" type="submit">Save student result</button>
                      <p class="hint">Pass rule: at least 35 marks in every subject. Duplicate roll numbers are not allowed.</p>
                    </form>
                  </div>
                  <div class="panel">
                    <div class="table-head"><h3>Saved student records</h3><input id="search" class="search" type="search" placeholder="Search name or roll no."></div>
                    <div class="table-wrap"><table><thead><tr><th>Student</th><th>Roll no.</th><th>Total</th><th>Percent</th><th>Grade</th><th>Result</th></tr></thead><tbody id="studentRows"><tr><td colspan="6" class="empty">Loading records…</td></tr></tbody></table></div>
                  </div>
                </section>
                <div class="footer">Student Result Management System · Built with Java</div>
              </main>
              <script>
                const form = document.getElementById('studentForm');
                const rows = document.getElementById('studentRows');
                const notice = document.getElementById('notice');
                const search = document.getElementById('search');
                let students = [];

                function escapeHtml(value) {
                  return String(value).replace(/[&<>\"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','\"':'&quot;',"'":'&#39;'}[ch]));
                }
                function showNotice(message, type) {
                  notice.textContent = message;
                  notice.className = 'notice ' + type;
                  window.setTimeout(() => { notice.className = 'notice'; }, 4000);
                }
                function renderStudents() {
                  const query = search.value.trim().toLowerCase();
                  const filtered = students.filter(s => s.name.toLowerCase().includes(query) || s.rollNo.toLowerCase().includes(query));
                  document.getElementById('totalCount').textContent = students.length;
                  document.getElementById('passedCount').textContent = students.filter(s => s.result === 'PASS').length;
                  const avg = students.length ? students.reduce((sum, s) => sum + s.percentage, 0) / students.length : 0;
                  document.getElementById('averagePercent').textContent = avg.toFixed(2) + '%';
                  if (!filtered.length) {
                    rows.innerHTML = `<tr><td colspan="6" class="empty">${students.length ? 'No matching students found.' : 'No records yet. Add the first student using the form.'}</td></tr>`;
                    return;
                  }
                  rows.innerHTML = filtered.map(s => `<tr>
                    <td><strong>${escapeHtml(s.name)}</strong></td><td class="muted">${escapeHtml(s.rollNo)}</td>
                    <td>${s.total}/500</td><td>${Number(s.percentage).toFixed(2)}%</td><td><strong>${escapeHtml(s.grade)}</strong></td>
                    <td><span class="pill ${s.result === 'PASS' ? 'pass' : 'fail'}">${s.result}</span></td></tr>`).join('');
                }
                async function loadStudents() {
                  try {
                    const response = await fetch('/api/students');
                    if (!response.ok) throw new Error('Could not load records.');
                    const data = await response.json();
                    students = data.students || [];
                    renderStudents();
                  } catch (error) {
                    rows.innerHTML = '<tr><td colspan="6" class="empty">Could not connect to the Java server. Refresh the page.</td></tr>';
                  }
                }
                form.addEventListener('submit', async event => {
                  event.preventDefault();
                  const formData = new FormData(form);
                  const body = new URLSearchParams(formData);
                  try {
                    const response = await fetch('/api/students', {method:'POST', headers:{'Content-Type':'application/x-www-form-urlencoded'}, body});
                    const data = await response.json();
                    if (!response.ok) throw new Error(data.error || 'Could not save this result.');
                    form.reset();
                    showNotice('Student result saved successfully.', 'ok');
                    await loadStudents();
                  } catch (error) {
                    showNotice(error.message, 'error');
                  }
                });
                search.addEventListener('input', renderStudents);
                loadStudents();
              </script>
            </body>
            </html>
            """;
}
