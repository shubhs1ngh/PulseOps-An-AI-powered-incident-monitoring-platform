package com.pulseops.service;

import java.time.Duration;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;

@Service
public class LoginAttempts {
    private final StringRedisTemplate redis;

    public LoginAttempts(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void check(String email) {
        String key = "pulseops:failed:" + email;
        var failures = redis.opsForZSet();
        // Each failure is scored by time so only the last minute counts.
        failures.removeRangeByScore(key, 0, System.currentTimeMillis() - 60_000);
        if (failures.size(key) >= 5) {
            throw new ResponseStatusException(TOO_MANY_REQUESTS, "Try again in a minute");
        }
    }

    public void recordFailure(String email) {
        String key = "pulseops:failed:" + email;
        redis.opsForZSet().add(key, UUID.randomUUID().toString(), System.currentTimeMillis());
        redis.expire(key, Duration.ofMinutes(1));
    }
}
