package com.pulseops.controller;

import com.pulseops.service.HealthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {
    private final HealthService service;

    public HealthController(HealthService service) {
        this.service = service;
    }

    @GetMapping("/api/health")
    public ResponseEntity<Health> check() {
        boolean database = service.databaseReady();
        boolean redis = service.redisReady();
        int status = database && redis ? 200 : 503;
        return ResponseEntity.status(status).body(new Health(database, redis));
    }

    public record Health(boolean postgres, boolean redis) {}
}
