# Student Result Management System

A beginner-friendly Java web application that lets you enter student marks, calculates total/percentage/grade/pass-fail, and displays saved records in a browser.

## Requirements

- JDK 17 or newer
- Visual Studio Code (or another code editor)
- A modern web browser

This project uses Java's built-in HTTP server. No external libraries or database installation are needed for this first version.

## Run in VS Code on Windows

1. Extract this project folder.
2. Open the folder in VS Code.
3. Open **Terminal → New Terminal**.
4. Check Java is installed:

   ```powershell
   java -version
   javac -version
   ```

5. Compile:

   ```powershell
   javac --add-modules jdk.httpserver StudentResult.java
   ```

6. Run:

   ```powershell
   java --add-modules jdk.httpserver StudentResult
   ```

7. Open this address in your browser:

   http://localhost:8080

   If port 8080 is already in use, stop the other app or run with a different port:

   ```powershell
   java -Dapp.port=8081 --add-modules jdk.httpserver StudentResult
   ```

   Then open `http://localhost:8081`.

Stop the server by pressing `Ctrl+C` in the VS Code terminal.

## Features

- Add a student name and unique roll number.
- Enter marks for English, Mathematics, Science, Computer, and Hindi.
- Validate that each mark is between 0 and 100.
- Calculate total, percentage, grade, and pass/fail result.
- Require at least 35 marks in every subject to pass.
- Search saved records by student name or roll number.
- Keep records in a local `students.tsv` file so they remain after restarting the app.
- Show total student count, number passed, and average percentage.

## Grade rules used in this demo

- 90% and above: A+
- 80–89.99%: A
- 70–79.99%: B
- 60–69.99%: C
- 50–59.99%: D
- 35–49.99%: E
- Fail in any subject: F / FAIL

These are sample project rules, not an official school or university grading policy. Change them to match the intended institution if needed.

## Important notes

- This is a learning/demo project. Use fictional sample student data while testing; it has no user login or access control and should not be used to store real students' private information on a public server.
- `students.tsv` is created automatically in the same folder when the first student is saved.
- The initial version stores data in a local file, not in a production database.
- For a public deployment, add authentication, database storage, HTTPS, and appropriate privacy/security protections first.

## Suggested GitHub description

A Java-based Student Result Management web app with a responsive browser interface, form validation, automatic result calculation, search, and local file persistence.


## Live demo deployment (optional)

A `Dockerfile` is included for a Java-compatible host such as Render. Push the project folder to a GitHub repository, create a **Web Service** on the host, select Docker as the runtime, and deploy the repository. The host will provide a public service URL. A custom domain is optional and normally requires registering a domain name separately.

The free Render Java option currently has limited resources and sleeps after 15 minutes without traffic. Its free service filesystem is ephemeral, so records written to `students.tsv` can disappear after a restart, spin-down, or redeploy. This first version also has no sign-in or access-control system. **Use only fictional sample data in any public deployment; do not enter real students' personal information or marks.**
