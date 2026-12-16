package com.pulseops.security;

import com.pulseops.exception.ApiErrors;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.SecurityFilterChain;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

@Configuration
public class SecurityConfig {
    @Bean
    BCryptPasswordEncoder passwords() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecretKey signingKey(@Value("${app.jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalArgumentException("JWT_SECRET requires 32 bytes");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder encoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder decoder(SecretKey key) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(new JwtTimestampValidator(Duration.ZERO));
        return decoder;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, ApiErrors errors) throws Exception {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);

        // Clients send tokens explicitly in the Authorization header. No cookie sessions.
        http.csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/health", "/api/public/status", "/api/auth/register", "/api/auth/login").permitAll()
                .requestMatchers("/api/users", "/api/users/**").hasRole("ADMIN")
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/services/**", "/api/incidents/**").authenticated()
                .requestMatchers("/api/services/**", "/api/incidents/**").hasAnyRole("ADMIN", "DEVELOPER")
                .anyRequest().authenticated())
            .oauth2ResourceServer(oauth -> oauth
                .bearerTokenResolver(request -> {
                    // Browsers cannot set Authorization on a WebSocket handshake.
                    if (request.getRequestURI().equals("/api/live")) {
                        String header = request.getHeader("Sec-WebSocket-Protocol");
                        if (header != null && header.startsWith("jwt.")) return header.substring(4).split(",")[0].trim();
                    }
                    return new org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver()
                        .resolve(request);
                })
                .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint((req, res, ex) -> errors.write(res, 401, "Sign in required"))
                .accessDeniedHandler((req, res, ex) -> errors.write(res, 403, "Access denied")))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, cause) -> errors.write(res, 401, "Sign in required"))
                .accessDeniedHandler((req, res, cause) -> errors.write(res, 403, "Access denied")));
        return http.build();
    }
}
