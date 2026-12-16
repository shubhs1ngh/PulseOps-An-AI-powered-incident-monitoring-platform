package com.pulseops.monitor;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProbeTest {
    @Test
    void httpFailureRecoveryAndUnsafeRedirect() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        AtomicInteger status = new AtomicInteger(503);
        server.createContext("/",exchange -> {
            if (status.get()==302) exchange.getResponseHeaders().add("Location","http://127.0.0.1/");
            exchange.sendResponseHeaders(status.get(),-1);
            exchange.close();
        });
        server.start();
        try {
            // Only the isolated test fixture can use a local address.
            var probe = new Probe(new PublicAddress() {
                @Override public InetAddress[] resolve(String host) throws UnknownHostException {
                    if (host.equals("fixture.test")) return InetAddress.getAllByName("127.0.0.1");
                    return super.resolve(host);
                }
            });
            String url = "http://fixture.test:"+server.getAddress().getPort();
            var site = new Registry.Site(1,"Fixture",url,"GET",200,30,5000,false,true,"PENDING",0);
            assertEquals(503,probe.check(site).code());
            status.set(200);
            assertTrue(probe.check(site).success());
            status.set(302);
            assertNull(probe.check(site).code());
        } finally { server.stop(0); }
    }
}
