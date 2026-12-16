package com.pulseops.monitor;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Repository
public class Registry {
    final JdbcClient sql;
    private final PublicAddress addresses;

    public Registry(JdbcClient sql, PublicAddress addresses) {
        this.sql = sql;
        this.addresses = addresses;
    }

    public record Site(long id, String name, String url, String method, int expectedStatus,
                       int intervalSec, int timeoutMs, boolean isPublic, boolean active,
                       String state, int version) {}

    Site get(long id) {
        return sql.sql("SELECT * FROM services WHERE id=?").param(id).query(Site.class)
            .optional().orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Service not found"));
    }

    List<Site> list(int page, int size) {
        return sql.sql("SELECT * FROM services ORDER BY id LIMIT ? OFFSET ?")
            .params(size, (long) page * size).query(Site.class).list();
    }

    Site save(Long id, Target t, long owner) {
        if (t.timeoutMs() >= t.intervalSec() * 1000)
            throw new ResponseStatusException(BAD_REQUEST, "Timeout must be shorter than interval");
        addresses.validate(t.url());
        String query = id == null ? """
            INSERT INTO services(name,url,method,expected_status,interval_sec,timeout_ms,is_public,active,created_by)
            VALUES (?,?,?,?,?,?,?,?,?) RETURNING *
            """ : """
            UPDATE services SET name=?,url=?,method=?,expected_status=?,interval_sec=?,timeout_ms=?,
            is_public=?,active=?,version=version+1,next_check=now() WHERE id=? RETURNING *
            """;
        return sql.sql(query).params(t.name().trim(), t.url(), t.method(), t.expectedStatus(),
            t.intervalSec(), t.timeoutMs(), t.isPublic(), t.active(), id == null ? owner : id)
            .query(Site.class).optional().orElseThrow(() -> new ResponseStatusException(NOT_FOUND,"Service not found"));
    }

    void delete(long id) {
        if (sql.sql("DELETE FROM services WHERE id=?").param(id).update() == 0)
            throw new ResponseStatusException(NOT_FOUND,"Service not found");
    }

    List<Site> due() {
        return sql.sql("SELECT * FROM services WHERE active AND next_check<=now() ORDER BY next_check LIMIT 100")
            .query(Site.class).list();
    }
}
