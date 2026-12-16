package com.pulseops;

import com.fasterxml.jackson.databind.*;
import com.pulseops.entity.*;
import com.pulseops.repository.UserRepository;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties="monitor.enabled=false")
@AutoConfigureMockMvc
@Transactional
class AccountTest {
    @Autowired MockMvc api;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired BCryptPasswordEncoder passwords;
    @Autowired JwtEncoder encoder;

    private final String email = UUID.randomUUID() + "@example.test";
    private final String password = UUID.randomUUID().toString();

    private JsonNode call(MockHttpServletRequestBuilder request, int expected) throws Exception {
        var response = api.perform(request.contentType("application/json"))
            .andExpect(status().is(expected)).andReturn().getResponse();
        String body = response.getContentAsString();
        assertFalse(body.contains(password));
        assertFalse(body.contains("passwordHash"));
        JsonNode result = json.readTree(body);
        if (expected >= 400) {
            assertEquals(expected, result.path("status").asInt());
            assertTrue(result.path("fieldErrors").isObject());
            assertTrue(result.path("message").isTextual());
        }
        return result;
    }

    private JsonNode register(String secret, int expected) throws Exception {
        var body = Map.of("name", "Demo", "email", email, "password", secret, "role", "ADMIN");
        return call(post("/api/auth/register").content(json.writeValueAsString(body)), expected);
    }

    private JsonNode login(String address, String secret, int expected) throws Exception {
        var body = Map.of("email", address, "password", secret);
        return call(post("/api/auth/login").content(json.writeValueAsString(body)), expected);
    }

    @Test
    void signupRejectsShortPasswordsAndDuplicates() throws Exception {
        assertTrue(register("short", 400).path("fieldErrors").has("password"));
        assertEquals("VIEWER", register(password, 201).path("role").asText());
        assertTrue(passwords.matches(password, users.findByEmail(email).orElseThrow().getPasswordHash()));
        register(password, 409);
    }

    @Test
    void repeatedFailuresAreLimited() throws Exception {
        register(password, 201);
        var unknown = login("other-" + email, "wrong", 401);
        for (int i = 0; i < 5; i++) {
            assertEquals(unknown, login(email, "wrong", 401));
        }
        login(email.toUpperCase(Locale.ROOT), "wrong", 429);
    }

    @Test
    void missingAndExpiredTokensFail() throws Exception {
        call(get("/api/auth/me"), 401);
        var claims = JwtClaimsSet.builder().subject("1").claim("role", "ADMIN")
            .issuedAt(Instant.now().minusSeconds(120)).expiresAt(Instant.now().minusSeconds(60)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String expired = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        call(get("/api/auth/me").header("Authorization", "Bearer " + expired), 401);
    }

    @Test
    void onlyAdminChangesRolesAndOldTokenKeepsOriginalRole() throws Exception {
        long id = register(password, 201).get("id").asLong();
        String viewer = "Bearer " + login(email, password, 200).get("token").asText();
        call(get("/api/users").header("Authorization", viewer), 403);
        String change = json.writeValueAsString(Map.of("role", "DEVELOPER"));
        call(patch("/api/users/{id}/role", id).header("Authorization", viewer).content(change), 403);

        User admin = new User("Test admin", "admin-" + email, passwords.encode(password));
        admin.changeRole(Role.ADMIN);
        users.saveAndFlush(admin);
        String token = "Bearer " + login(admin.getEmail(), password, 200).get("token").asText();
        call(get("/api/users?size=1").header("Authorization", token), 200);
        call(patch("/api/users/{id}/role", admin.getId()).header("Authorization", token).content(change), 400);
        call(patch("/api/users/-1/role").header("Authorization", token).content(change), 404);
        call(patch("/api/users/{id}/role", id).header("Authorization", token).content(change), 200);
        var me = call(get("/api/auth/me").header("Authorization", viewer), 200);
        assertEquals("VIEWER", me.get("role").asText());
        assertEquals("DEVELOPER", login(email, password, 200).at("/user/role").asText());
    }
}
