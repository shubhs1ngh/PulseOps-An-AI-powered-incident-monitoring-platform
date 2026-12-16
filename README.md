# PulseOps

A Java 21 monitoring project for small teams. Register an HTTP endpoint, compare its responses with the expected status, and follow an outage from the first failed check to recovery.

![Dashboard with illustrative data](docs/dashboard.png)

## Start on Windows

1. Extract the ZIP to a new directory. In VS Code, open the folder containing start.ps1. Start Docker Desktop in Linux container mode.
2. In PowerShell, run the command below. The script creates a private .env file if missing, builds both images and opens the dashboard after the health endpoint passes. The first build downloads dependencies. A local JDK or Node installation is unnecessary for this route.

```powershell
.\start.ps1
```

If your PowerShell policy restricts scripts, copy .env.example to .env manually. Set independent random DB_PASSWORD, ADMIN_PASSWORD and JWT_SECRET values. Use 32 or more random bytes for the signing key, and a password of 8 to 72 UTF-8 bytes. Choose an admin email. Run `docker compose up --build -d` and open http://127.0.0.1:3000.

3. Open .env locally and use ADMIN_EMAIL and ADMIN_PASSWORD to sign in. Do not share this file. New registrations always start as viewers. To promote a viewer, use Team as the admin, then sign in again as the viewer.
4. Click Add service. Enter the public HTTPS URL of an endpoint you own or have permission to monitor. Choose GET or HEAD, expected status 200, interval 30 seconds and timeout 5000 ms. Do not include secrets in URLs. Private hosts are blocked. The public visibility toggle shares the name, state and 24-hour uptime.
5. To stop, run `docker compose down`. Retain the PostgreSQL volume and original .env for later use. The admin account is seeded only if no administrator exists.

If upgrading, back up your existing database and .env. Use the same Compose project name to reuse the intended volume. Flyway runs V2 against the existing users table. Do not edit V1. The new build starts with an empty dashboard on a fresh database. All screenshots use sample data.

## Interview demo

- Introduce the question. “How do we detect outages without creating a new alert for every failure?”
- Add your controlled endpoint. Use a stable expected response, then make the endpoint return 503 for at least three checks. The first failure changes current state. The third consecutive failure opens one incident. Additional failures leave it open.
- Open Incidents to review its timestamp and suggested next steps. A local explanation appears when the AI provider is unavailable. Restore HTTP 200. One success changes current state to UP. The second consecutive success resolves the incident.
- Open Public status without logging in. A viewer can inspect services but cannot edit them. Deleting a service permanently removes its history. Pause it to retain records.
- The separate PulseOps_Preview.html runs offline with sample data. Changes disappear when you reload it. The tests below exercise the actual recorder, API and WebSocket.

## Architecture

```mermaid
flowchart TD
  UI[React and TypeScript] --> Proxy[Nginx]
  Proxy --> API[Spring Security and REST]
  API --> DB[(PostgreSQL)]
  API --> Redis[(Redis)]
  Timer[Scheduler] --> Probe[HTTP check]
  Probe --> Record[Recorder transaction]
  Record --> DB
  Record --> Events[After commit]
  Events --> Redis
  Events --> Live[WebSocket]
  Live --> UI
  Events --> Mail[Email]
  Events --> Advice[AI or local advice]
  Advice --> DB
```

### Read the source in this order

| Area | Start here | What to explain |
| --- | --- | --- |
| 1. Setup | PulseOpsApplication, resources/db/migration | Flyway versions the schema. Hibernate validates user mappings. |
| 2. Accounts | AccountController, AccountService, SecurityConfig | BCrypt hashes passwords. JWT carries user ID, role and expiry. |
| 3. Registry | MonitoringApi, Registry, PublicAddress | The controller receives a DTO. Parameterized SQL stores it after validation. |
| 4. Monitoring | Checker, Probe, Recorder, Reports | Six bounded workers check due services. A set prevents overlapping checks in one JVM. A partial unique index enforces one open incident per service. |
| 5. Integrations | Live, Notifications, AdviceService, ChatProvider | Events fire after commit. SMTP and AI calls run asynchronously. |
| 6. Frontend | frontend/api.ts, forms.tsx | Session token, sign-in, registration, field validation and service editing. |
| 7. Dashboard | frontend/main.tsx | Authenticated WebSocket refresh, reconnect, polling fallback, charts and public view. |
| 8. Delivery | docker-compose.yml and .github/workflows/test.yml | Run four services locally. CI builds and verifies a fresh checkout. |

Backend Java files are under backend/src/main/java/com/pulseops. The monitoring classes share the monitor package. JPA handles accounts. JDBC makes time-window queries and the incident transaction explicit. Metrics use successful checks divided by all checks in the selected window. No checks means no percentage. The history strip groups results into 24 blocks. Each block shows one hour or the lowest hourly uptime in a seven-hour group. Green means 100%, amber means partial success, red means zero, and grey means no checks. Select a service name to see its response-time chart. Metrics refresh every minute and on status changes. Paused periods create no checks.

### Interview questions

- **Why store the last three checks?** The complete history is saved, but the latest three rows suffice to recognize both transitions. A mixed sequence breaks a streak.
- **What if Redis fails?** PostgreSQL remains authoritative for status and incidents. Redis holds a short-lived status copy and rate limits. Login and manual regeneration need Redis. The health endpoint reports 503 during an outage.
- **How do you prevent unsafe requests?** Reject unsupported schemes and local, private or metadata destinations. Repeat checks on every redirect and resolve through the same validator when connecting. Production should also restrict outbound networking.
- **Why use one application?** One transaction records a check and updates the incident. A second scheduler replica would need a distributed lease. Keep one backend replica.
- **What can fail after commit?** Email and analysis are best-effort. A crash can lose a notification. For retries and guaranteed processing, persist an outbox with the incident.

## Development and tests

Use a disposable local database. Create .env as above. Stop the full stack first. Install JDK 21 and Node 22.12+ for source development.

```powershell
docker compose up -d --wait postgres redis
cd backend
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

In a second terminal from the root run the following.

```powershell
cd frontend
npm ci
npm run build
npm run dev
```

Open the link printed by Vite. Its proxy forwards /api/ and WebSocket requests to port 8080. The API health check is `curl.exe -i http://127.0.0.1:8080/api/health`. Expect HTTP 200 with postgres and redis true. For the Docker stack use port 3000 instead. See [account demo](docs/Accounts.md) for PowerShell examples in development mode.

Tests use ordinary PostgreSQL and Redis connections. The HTTP fixture binds to loopback only in a test. MonitorTest supplies a deterministic sequence to Recorder and checks the signed-in WebSocket, role restrictions, one incident, 37.5% uptime, local advice and recovery. The suite does not wait through a live internet outage. Duplicate-key log entries are expected in the registration tests. Do not run tests against production.

## Optional integrations and deployment

- The default mode sends no external email or AI requests. To enable SMTP, set all mail entries shown in .env.example for an authenticated STARTTLS server and a verified sender. Configure real recipient accounts before enabling. One send is attempted per admin and developer for each open and resolution. No retries are persisted.
- To enable AI suggestions set AI_KEY and AI_MODEL for a compatible OpenAI chat completions model supporting JSON output. This can incur charges. Only response codes, latency and trimmed error labels leave the service. No monitored URL or credentials are included in the prompt. Regeneration is limited to once per incident per minute.
- Restart the backend after configuration changes. Use fresh secrets in production. For a self-managed Linux host, point a DNS name at the server, set SITE_DOMAIN in .env to the hostname alone, allow inbound TCP 80 and 443, then run `docker compose -f docker-compose.yml -f compose.https.yml up -d --build`. The optional Caddy gateway handles TLS. Keep the database and Redis ports loopback-only. Verify /api/health and the LIVE indicator over HTTPS. No cloud domain is provisioned by this project.
- Treat this as a portfolio build. Before public use, restrict signups and authorized destinations, enforce outbound network policy, add retention and backups, protect the WebSocket protocol header from logging, and load-test the scheduler. A changed role is effective on the next login. Previously issued tokens remain valid until expiry.

## Troubleshooting

- Docker daemon unavailable. Start Docker Desktop and check `docker compose version`.
- Database authentication fails. Verify the original volume credentials. Editing .env does not change an existing database password.
- A 502 while starting usually means the Java server is still starting. Check `docker compose logs backend` and try again.
- No checks appear. Verify monitoring is enabled, the domain resolves publicly, and the backend can reach it. A new interval starts after the last check finishes.
