package com.pulseops.service;

import com.pulseops.dto.Accounts.*;
import com.pulseops.entity.*;
import com.pulseops.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class AccountService {
    private final UserRepository users;
    private final BCryptPasswordEncoder passwords;
    private final LoginAttempts attempts;
    private final JwtEncoder encoder;
    private final int minutes;
    private final String dummyHash;

    public AccountService(UserRepository users, BCryptPasswordEncoder passwords,
                          LoginAttempts attempts, JwtEncoder encoder,
                          @Value("${app.jwt.minutes}") int minutes) {
        this.users = users;
        this.passwords = passwords;
        this.attempts = attempts;
        this.encoder = encoder;
        if (minutes < 1) throw new IllegalArgumentException("Token lifetime must be positive");
        this.minutes = minutes;
        this.dummyHash = passwords.encode("unused");
    }

    public Profile register(Registration request) {
        if (tooLong(request.password())) {
            throw new ResponseStatusException(BAD_REQUEST, "BCrypt accepts up to 72 UTF-8 bytes");
        }
        User user = new User(request.name(), request.email(), passwords.encode(request.password()));
        try {
            return Profile.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException error) {
            throw new ResponseStatusException(CONFLICT, "Email already registered");
        }
    }

    public Session login(Login request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        attempts.check(email);
        var account = users.findByEmail(email);
        // Do the same expensive password check even when the email is unknown.
        String hash = account.map(User::getPasswordHash).orElse(dummyHash);
        if (tooLong(request.password()) || !passwords.matches(request.password(), hash) || account.isEmpty()) {
            attempts.recordFailure(email);
            throw new ResponseStatusException(UNAUTHORIZED, "Invalid email or password");
        }
        User user = account.get();
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(minutes * 60L);
        var claims = JwtClaimsSet.builder()
            .subject(user.getId().toString()).claim("role", user.getRole().name())
            .issuedAt(now).expiresAt(expiry).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Session(token, expiry, Profile.from(user));
    }

    private boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > 72;
    }

    private User find(long id) {
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));
    }

    public Profile current(Jwt token) {
        User user = find(Long.parseLong(token.getSubject()));
        // Report the role actually enforced for this session.
        return new Profile(user.getId(), user.getName(), user.getEmail(),
            Role.valueOf(token.getClaimAsString("role")));
    }

    public Users list(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ResponseStatusException(BAD_REQUEST, "Use page >= 0 and size 1 to 100");
        }
        Page<User> results = users.findAll(PageRequest.of(page, size, Sort.by("id")));
        return new Users(results.map(Profile::from).getContent(), page, results.getTotalElements());
    }

    public Profile changeRole(long adminId, long id, Role role) {
        if (adminId == id) throw new ResponseStatusException(BAD_REQUEST, "Cannot change your own role");
        User user = find(id);
        user.changeRole(role);
        return Profile.from(users.save(user));
    }
}
