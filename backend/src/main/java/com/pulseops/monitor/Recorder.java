package com.pulseops.monitor;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class Recorder {
    public record Event(long serviceId, String state, String kind, Long incidentId) {}
    private final JdbcTemplate db;
    private final ApplicationEventPublisher events;

    public Recorder(JdbcTemplate db, ApplicationEventPublisher events) {
        this.db=db;
        this.events=events;
    }

    @Transactional
    public void record(Registry.Site site, Probe.Result result) {
        String state = result.success() ? "UP" : "DOWN";
        // Ignore checks that were in flight while a service was edited or deleted.
        int updated = db.update("""
            UPDATE services SET state=?, next_check=clock_timestamp()+interval_sec*interval '1 second'
            WHERE id=? AND version=? AND active
            """,state,site.id(),site.version());
        if (updated==0) return;
        db.update("""
            INSERT INTO check_results(service_id,success,status_code,latency_ms,error) VALUES(?,?,?,?,?)
            """,site.id(),result.success(),result.code(),result.latency(),result.error());
        events.publishEvent(new Event(site.id(),state,"CHECK",null));
        var recent = db.queryForList("""
            SELECT success FROM check_results WHERE service_id=? ORDER BY checked_at DESC,id DESC LIMIT 3
            """,Boolean.class,site.id());
        List<Long> changed = List.of();
        if (recent.equals(List.of(false,false,false))) {
            changed = db.queryForList("""
                INSERT INTO incidents(service_id) VALUES(?) ON CONFLICT DO NOTHING RETURNING id
                """,Long.class,site.id());
        } else if (recent.size()>=2 && recent.get(0) && recent.get(1)) {
            changed = db.queryForList("""
                UPDATE incidents SET status='RESOLVED',resolved_at=clock_timestamp()
                WHERE service_id=? AND status='OPEN' RETURNING id
                """,Long.class,site.id());
        }
        if (!changed.isEmpty()) events.publishEvent(new Event(site.id(),state,
            result.success() ? "RESOLVED" : "OPEN",changed.get(0)));
    }
}
