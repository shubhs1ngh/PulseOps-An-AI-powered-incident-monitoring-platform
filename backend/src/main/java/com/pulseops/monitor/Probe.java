package com.pulseops.monitor;

import java.net.*;
import java.util.concurrent.*;
import org.apache.hc.client5.http.*;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.*;
import org.apache.hc.client5.http.impl.classic.*;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

@Component
public class Probe {
    public record Result(boolean success, Integer code, int latency, String error) {}
    private final PublicAddress addresses;
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().factory());

    @jakarta.annotation.PreDestroy
    void stop() { deadlines.shutdownNow(); }

    public Probe(PublicAddress addresses) { this.addresses = addresses; }

    Result check(Registry.Site site) {
        long start = System.nanoTime();
        try {
            int code = request(site,start);
            boolean ok = code == site.expectedStatus();
            return new Result(ok,code,elapsed(start),ok ? null : "Unexpected HTTP status");
        } catch (Exception error) {
            return new Result(false,null,elapsed(start),error instanceof SocketTimeoutException ||
                elapsed(start)>=site.timeoutMs() ? "Timeout" : "Address blocked or connection failed");
        }
    }

    private int elapsed(long start) { return (int)((System.nanoTime()-start)/1_000_000); }

    private int request(Registry.Site site, long start) throws Exception {
        DnsResolver dns = new DnsResolver() {
            public InetAddress[] resolve(String host) throws UnknownHostException { return addresses.resolve(host); }
            public String resolveCanonicalHostname(String host) { return host; }
        };
        var config = ConnectionConfig.custom().setConnectTimeout(Timeout.ofMilliseconds(site.timeoutMs())).build();
        var pool = PoolingHttpClientConnectionManagerBuilder.create().setDnsResolver(dns)
            .setDefaultConnectionConfig(config).build();
        try (var client = HttpClients.custom().setConnectionManager(pool).disableAutomaticRetries()
                .disableCookieManagement().disableRedirectHandling().build()) {
            String url = site.url();
            for (int hop=0; hop<=3; hop++) {
                URI uri = addresses.validate(url);
                int remaining = site.timeoutMs()-elapsed(start);
                if (remaining<=0) throw new SocketTimeoutException();
                var request = new HttpUriRequestBase(site.method(),uri);
                request.setConfig(RequestConfig.custom().setResponseTimeout(Timeout.ofMilliseconds(remaining)).build());
                var deadline = deadlines.schedule(() -> { request.cancel(); },remaining,TimeUnit.MILLISECONDS);
                try (var response = client.executeOpen(null,request,null)) {
                    int code = response.getCode();
                    var location = response.getFirstHeader("Location");
                    if (code==site.expectedStatus() || location==null ||
                        !java.util.Set.of(301,302,303,307,308).contains(code)) return code;
                    url = uri.resolve(location.getValue()).toString();
                } finally {
                    deadline.cancel(false);
                }
            }
        }
        throw new ProtocolException("Too many redirects");
    }
}
