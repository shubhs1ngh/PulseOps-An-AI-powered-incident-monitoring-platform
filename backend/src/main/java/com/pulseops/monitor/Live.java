package com.pulseops.monitor;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.event.TransactionalEventListener;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods=false)
@EnableWebSocket
@RestController
public class Live extends TextWebSocketHandler implements WebSocketConfigurer {
    private final Map<WebSocketSession,Instant> clients = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public Live(StringRedisTemplate redis, ObjectMapper json) { this.redis=redis; this.json=json; }

    public void registerWebSocketHandlers(WebSocketHandlerRegistry routes) {
        routes.addHandler(this,"/api/live").setHandshakeHandler(new org.springframework.web.socket.server.support.DefaultHandshakeHandler() {
            @Override protected String selectProtocol(java.util.List<String> requested, WebSocketHandler handler) {
                return requested.contains("pulseops") ? "pulseops" : null;
            }
        });
    }

    public void afterConnectionEstablished(WebSocketSession socket) {
        var auth = (org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken) socket.getPrincipal();
        clients.put(socket,auth.getToken().getExpiresAt());
    }

    public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
        clients.remove(socket);
    }

    @TransactionalEventListener
    public void broadcast(Recorder.Event event) throws Exception {
        var message = new TextMessage(json.writeValueAsString(event));
        for (var entry : clients.entrySet()) {
            var socket = entry.getKey();
            try {
                synchronized (socket) {
                    if (Instant.now().isBefore(entry.getValue())) socket.sendMessage(message);
                    else socket.close();
                }
            } catch (Exception closed) { clients.remove(socket); }
        }
        if (event.kind().equals("CHECK")) {
            try { redis.opsForValue().set("pulseops:state:"+event.serviceId(),event.state(),Duration.ofDays(2)); }
            catch (org.springframework.dao.DataAccessException ignored) { /* PostgreSQL is authoritative. */ }
        }
    }
}
