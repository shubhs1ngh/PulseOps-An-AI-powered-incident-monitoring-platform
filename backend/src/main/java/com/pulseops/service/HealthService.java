package com.pulseops.service;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class HealthService {
    private final JdbcTemplate database;
    private final RedisConnectionFactory redis;

    public HealthService(JdbcTemplate database, RedisConnectionFactory redis) {
        this.database = database;
        this.redis = redis;
    }

    public boolean databaseReady() {
        try {
            database.execute("SELECT id FROM users LIMIT 0");
            return true;
        } catch (DataAccessException error) {
            return false;
        }
    }

    public boolean redisReady() {
        try (RedisConnection connection = redis.getConnection()) {
            return "PONG".equals(connection.ping());
        } catch (DataAccessException error) {
            return false;
        }
    }
}
