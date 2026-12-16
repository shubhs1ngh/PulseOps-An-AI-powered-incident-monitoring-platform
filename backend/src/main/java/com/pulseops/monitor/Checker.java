package com.pulseops.monitor;

import java.util.*;
import java.util.concurrent.*;
import jakarta.annotation.PreDestroy;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Component
@EnableScheduling
@ConditionalOnProperty(name="monitor.enabled",matchIfMissing=true)
public class Checker {
    private final Registry registry;
    private final Probe probe;
    private final Recorder recorder;
    private final Set<Long> busy = ConcurrentHashMap.newKeySet();
    private final ExecutorService workers = Executors.newFixedThreadPool(6);

    public Checker(Registry registry, Probe probe, Recorder recorder) {
        this.registry=registry;
        this.probe=probe;
        this.recorder=recorder;
    }

    @Scheduled(fixedDelay=1000)
    public void tick() {
        for (var site : registry.due()) {
            if (busy.size()>=6) break;
            if (!busy.add(site.id())) continue;
            workers.execute(() -> {
                try { recorder.record(site,probe.check(site)); }
                finally { busy.remove(site.id()); }
            });
        }
    }

    @PreDestroy
    void stop() { workers.shutdownNow(); }
}
