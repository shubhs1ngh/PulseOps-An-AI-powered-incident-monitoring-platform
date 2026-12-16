package com.pulseops.monitor;

import com.pulseops.entity.*;
import com.pulseops.repository.UserRepository;
import com.pulseops.service.AccountService;
import com.pulseops.dto.Accounts.Login;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.net.*;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"monitor.enabled=false","AI_KEY=","MAIL_FROM=alerts@example.test"})
@Import(MonitorTest.MailConfig.class)
class MonitorTest {
    @TestConfiguration
    static class MailConfig {
        @Bean
        Inbox mailSender() { return new Inbox(); }
    }

    static class Inbox extends JavaMailSenderImpl {
        final List<SimpleMailMessage> messages = new CopyOnWriteArrayList<>();
        @Override public void send(SimpleMailMessage message) { messages.add(message); }
    }

    @Autowired Inbox inbox;
    @Autowired Registry registry;
    @Autowired PublicAddress addresses;
    @Autowired Recorder recorder;
    @Autowired Reports reports;
    @Autowired JdbcTemplate sql;
    @Autowired UserRepository users;
    @Autowired BCryptPasswordEncoder passwords;
    @Autowired AccountService accounts;
    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final String body = """
        {"name":"Test","url":"https://1.1.1.1","method":"HEAD","expectedStatus":200,
        "intervalSec":30,"timeoutMs":1000,"isPublic":true,"active":true}
        """;

    long emailsFor(String address) {
        return inbox.messages.stream().filter(m -> address.equals(m.getTo()[0])).count();
    }

    @Test
    void blocksUnsafeTargets() {
        for (String url : List.of("http://localhost","http://[::1]","http://127.0.0.1",
                "http://10.0.0.1","http://192.168.1.1","http://172.16.0.1","http://169.254.169.254",
                "http://100.100.100.200","http://[fd00::1]","http://0.0.0.0","file:///etc",
                "https://user@1.1.1.1","http://[::ffff:127.0.0.1]","http://metadata.google.internal")) {
            assertThrows(ResponseStatusException.class, () -> addresses.validate(url),url);
        }
    }

    HttpResponse<String> call(String method,String path,String token,String data) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/"+path)).timeout(java.time.Duration.ofSeconds(10))
            .header("Content-Type","application/json");
        if (token!=null) req.header("Authorization","Bearer "+token);
        return client.send(req.method(method,HttpRequest.BodyPublishers.ofString(data)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void registryOutageRecoveryAndLiveDelivery() throws Exception {
        String email=UUID.randomUUID()+"@example.test";
        String secret=UUID.randomUUID().toString();
        User user=users.save(new User("Demo",email,passwords.encode(secret)));
        try {
            Login login=new Login(email,secret);
            String viewer=accounts.login(login).token();
            assertEquals(403,call("POST","services",viewer,body).statusCode());
            assertEquals(200,call("GET","services",viewer,"").statusCode());
            assertEquals(401,call("GET","live",null,"").statusCode());
            user.changeRole(Role.DEVELOPER);
            users.save(user);
            String token=accounts.login(login).token();
            assertEquals(400,call("POST","services",token,body.replace("1000","30000")).statusCode());
            var created=call("POST","services",token,body);
            assertEquals(201,created.statusCode(),created.body());
            long id=sql.queryForObject("SELECT id FROM services WHERE created_by=?",Long.class,user.getId());
            assertEquals(200,call("PUT","services/"+id,token,body.replace("active\":true","active\":false")).statusCode());
            assertFalse(registry.get(id).active());
            assertEquals(200,call("PUT","services/"+id,token,body).statusCode());
            var site=registry.get(id);
            var events=new LinkedBlockingQueue<String>();
            var socket=client.newWebSocketBuilder().subprotocols("jwt."+token,"pulseops")
                .buildAsync(URI.create("ws://127.0.0.1:"+port+"/api/live"),new WebSocket.Listener() {
                    public CompletionStage<?> onText(WebSocket ws,CharSequence text,boolean last) {
                        events.add(text.toString());
                        ws.request(1);
                        return null;
                    }
                }).get(5,TimeUnit.SECONDS);
            for (boolean ok : List.of(false,false,false,false,true,false,true,true)) {
                recorder.record(site,new Probe.Result(ok,ok?200:503,15,ok?null:"Unexpected HTTP status"));
            }
            for(int i=0;i<10;i++) {
                String event=events.poll(3,TimeUnit.SECONDS);
                assertNotNull(event);
                if(i==3) assertTrue(event.contains("OPEN"));
                if(i==9) assertTrue(event.contains("RESOLVED"));
            }
            socket.abort();
            for(int i=0;i<50 && emailsFor(email)<2;i++) Thread.sleep(100);
            assertEquals(2, emailsFor(email));
            for (String kind : List.of("OPEN","RESOLVED")) {
                long count = inbox.messages.stream()
                    .filter(m -> email.equals(m.getTo()[0]) && m.getSubject().endsWith(kind)).count();
                assertEquals(1,count);
            }
            long incident=sql.queryForObject("SELECT id FROM incidents WHERE service_id=?",Long.class,id);
            assertEquals("RESOLVED",reports.incident(incident).get("status"));
            for(int i=0;i<30 && reports.incident(incident).get("source")==null;i++) Thread.sleep(100);
            assertEquals("LOCAL",reports.incident(incident).get("source"));
            String path="incidents/"+incident+"/summary";
            assertEquals(403,call("POST",path,viewer,"").statusCode());
            assertEquals(200,call("POST",path,token,"").statusCode());
            assertEquals(429,call("POST",path,token,"").statusCode());
            var status=call("GET","public/status",null,"");
            assertEquals(200,status.statusCode());
            assertFalse(status.body().contains("1.1.1.1"));
            assertTrue(status.body().contains("37.5"));
            assertTrue(call("GET","services/"+id+"/metrics?range=7d",viewer,"").body().contains("37.5"));
            assertEquals(403,call("DELETE","services/"+id,viewer,"").statusCode());
            assertEquals(204,call("DELETE","services/"+id,token,"").statusCode());
        } finally {
            sql.update("DELETE FROM services WHERE created_by=?",user.getId());
            users.deleteById(user.getId());
            client.shutdownNow();
        }
    }
}
