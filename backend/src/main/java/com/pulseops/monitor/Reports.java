package com.pulseops.monitor;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import java.util.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class Reports {
    private final JdbcClient sql;
    public Reports(JdbcClient sql) { this.sql = sql; }

    Map<String,Object> metrics(long id, String range) {
        int hours = switch (range) {
            case "24h" -> 24;
            case "7d" -> 168;
            default -> throw new ResponseStatusException(BAD_REQUEST,"Choose 24h or 7d");
        };
        String filter = " FROM check_results WHERE service_id=? AND checked_at >= now() - ? * interval '1 hour'";
        var totals = sql.sql("""
            SELECT count(*) AS checks, round(avg(success::int)*100,2) AS uptime,
            round(avg(latency_ms)) AS latency
            """ + filter).params(id,hours).query().singleRow();
        var points = sql.sql("""
            SELECT date_trunc('hour',checked_at) AS time, round(avg(success::int)*100,2) AS uptime,
            round(avg(latency_ms)) AS latency
            """ + filter + " GROUP BY 1 ORDER BY 1").params(id,hours).query().listOfRows();
        return Map.of("totals",totals,"points",points);
    }

    List<Map<String,Object>> status() {
        return sql.sql("""
            SELECT s.name, CASE WHEN s.active THEN s.state ELSE 'PAUSED' END AS state,
                   round(avg(r.success::int)*100,2) AS uptime
            FROM services s LEFT JOIN check_results r ON r.service_id=s.id AND r.checked_at>now()-interval '24 hours'
            WHERE s.is_public GROUP BY s.id ORDER BY s.id
            """).query().listOfRows();
    }

    private static final String INCIDENT = """
        SELECT i.*,s.name,a.summary,a.suggestions,a.source
        FROM incidents i JOIN services s ON s.id=i.service_id
        LEFT JOIN ai_summaries a ON a.incident_id=i.id
        """;

    List<Map<String,Object>> incidents(int page, int size) {
        return sql.sql(INCIDENT + " ORDER BY i.id DESC LIMIT ? OFFSET ?")
            .params(size,(long)size*page).query().listOfRows();
    }

    Map<String,Object> incident(long id) {
        var rows = sql.sql(INCIDENT + " WHERE i.id=?").param(id).query().listOfRows();
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND,"Incident not found");
        return rows.get(0);
    }

    List<Map<String,Object>> evidence(long id) {
        return sql.sql("""
            SELECT r.status_code,r.latency_ms,left(r.error,100) AS error FROM check_results r
            JOIN incidents i ON r.service_id=i.service_id
            WHERE i.id=? AND NOT r.success AND r.checked_at<=i.opened_at
            ORDER BY r.id DESC LIMIT 3
            """).param(id).query().listOfRows();
    }
}
