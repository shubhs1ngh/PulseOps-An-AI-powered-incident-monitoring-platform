CREATE TABLE services (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 name VARCHAR(100) NOT NULL, url VARCHAR(2048) NOT NULL,
 method TEXT NOT NULL CHECK(method IN ('GET','HEAD')),
 expected_status INT NOT NULL CHECK(expected_status BETWEEN 100 AND 599),
 interval_sec INT NOT NULL CHECK(interval_sec >= 30),
 timeout_ms INT NOT NULL CHECK(timeout_ms > 0 AND timeout_ms < interval_sec * 1000),
 is_public BOOLEAN NOT NULL, active BOOLEAN NOT NULL, created_by BIGINT REFERENCES users,
 version INT NOT NULL DEFAULT 0, state TEXT NOT NULL DEFAULT 'PENDING',
 next_check TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE check_results (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 service_id BIGINT NOT NULL REFERENCES services ON DELETE CASCADE,
 checked_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
 success BOOLEAN NOT NULL, status_code INT, latency_ms INT NOT NULL, error TEXT
);
CREATE INDEX result_history ON check_results(service_id, checked_at DESC);
CREATE TABLE incidents (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 service_id BIGINT NOT NULL REFERENCES services ON DELETE CASCADE,
 status TEXT NOT NULL DEFAULT 'OPEN',
 opened_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(), resolved_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX single_open ON incidents(service_id) WHERE status='OPEN';
CREATE TABLE ai_summaries (
 incident_id BIGINT PRIMARY KEY REFERENCES incidents ON DELETE CASCADE,
 summary TEXT NOT NULL, suggestions TEXT NOT NULL, source TEXT NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);
