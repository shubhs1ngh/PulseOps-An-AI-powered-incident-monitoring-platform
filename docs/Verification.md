# Verification and limits

The Java integration suite uses PostgreSQL 16 and Redis 7 running as separate local processes. The tests use a disposable database, with scheduling disabled to keep the sequence reproducible. The workspace has Java 21 compiler modules without a full JDK release archive, so Maven ran with source and target 21. The distributed pom uses the standard release 21 setting on a full JDK.

- AccountTest covers validation, duplicate signup, role restrictions, missing and expired tokens, throttling and role changes.
- PulseOpsTest covers dependency health and user persistence.
- ProbeTest contacts an isolated HTTP fixture and verifies HTTP 503, recovery to 200 and refusal of a loopback redirect.
- MonitorTest calls a real Spring HTTP server, uses authenticated WebSockets and injects deterministic results into Recorder. Its mail sender captures messages in memory. No real recipient is contacted.
- The redesigned UI was tested in Chromium with simulated API responses and a simulated socket. The Java tests cover the earlier unchanged backend. The images use sample history. The mobile test checked a 390-pixel viewport for horizontal overflow.

The local test does not validate SMTP delivery, a paid AI model, public network availability, Docker images, GitHub Actions execution, a cloud domain or TLS. The included workflow uses Compose services rather than Testcontainers. No hosted account or secrets are bundled.
