package com.pulseops.monitor;

import jakarta.validation.Valid;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
public class MonitoringApi {
    private final Registry registry;
    private final Reports reports;
    private final AdviceService advice;

    public MonitoringApi(Registry registry, Reports reports, AdviceService advice) {
        this.registry = registry;
        this.reports = reports;
        this.advice = advice;
    }

    private void checkPage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(BAD_REQUEST, "Invalid page or size");
    }

    @GetMapping("/services")
    List<Registry.Site> list(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        checkPage(page,size);
        return registry.list(page,size);
    }

    @PostMapping("/services")
    @ResponseStatus(CREATED)
    Registry.Site create(@Valid @RequestBody Target target, @AuthenticationPrincipal Jwt token) {
        return registry.save(null, target, Long.parseLong(token.getSubject()));
    }

    @PutMapping("/services/{id}")
    Registry.Site edit(@PathVariable long id, @Valid @RequestBody Target target, @AuthenticationPrincipal Jwt token) {
        return registry.save(id, target, Long.parseLong(token.getSubject()));
    }

    @DeleteMapping("/services/{id}")
    @ResponseStatus(NO_CONTENT)
    void delete(@PathVariable long id) { registry.delete(id); }

    @GetMapping("/services/{id}/metrics")
    Object metrics(@PathVariable long id, @RequestParam(defaultValue="24h") String range) {
        registry.get(id);
        return reports.metrics(id,range);
    }

    @GetMapping("/incidents")
    Object incidents(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        checkPage(page,size);
        return reports.incidents(page,size);
    }

    @GetMapping("/incidents/{id}")
    Object incident(@PathVariable long id) { return reports.incident(id); }

    @PostMapping("/incidents/{id}/summary")
    Object regenerate(@PathVariable long id) {
        reports.incident(id);
        advice.regenerate(id);
        return reports.incident(id);
    }

    @GetMapping("/public/status")
    Object status() { return reports.status(); }
}
