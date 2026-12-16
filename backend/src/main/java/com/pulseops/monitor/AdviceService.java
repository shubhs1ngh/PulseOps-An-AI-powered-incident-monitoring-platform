package com.pulseops.monitor;

import java.time.Duration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;

@Service
public class AdviceService {
    private final Reports reports;
    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final AnalysisProvider provider;

    public AdviceService(Reports reports,JdbcTemplate db,StringRedisTemplate redis,AnalysisProvider provider) {
        this.reports=reports;
        this.db=db;
        this.redis=redis;
        this.provider=provider;
    }

    void regenerate(long id) {
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent("pulseops:summary:"+id,"1",Duration.ofMinutes(1))))
            throw new ResponseStatusException(TOO_MANY_REQUESTS,"Wait one minute before regenerating");
        generate(id);
    }

    void generate(long id) {
        var data = reports.evidence(id);
        AnalysisProvider.Advice result;
        try { result = provider.analyze(data.toString()); }
        catch (Exception unavailable) {
            result = new AnalysisProvider.Advice("Three consecutive failures. Latest check: " +
                (data.isEmpty() ? "no data" : data.get(0)),
                "Check the expected HTTP status, recent deployments and upstream logs. Verify connectivity and timeouts.","LOCAL");
        }
        db.update("""
            INSERT INTO ai_summaries(incident_id,summary,suggestions,source) VALUES(?,?,?,?)
            ON CONFLICT(incident_id) DO UPDATE SET summary=excluded.summary,suggestions=excluded.suggestions,
                source=excluded.source,created_at=now()
            """,id,result.summary(),result.suggestions(),result.source());
    }
}
