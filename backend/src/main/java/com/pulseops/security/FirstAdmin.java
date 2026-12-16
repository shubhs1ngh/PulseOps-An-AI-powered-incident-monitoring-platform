package com.pulseops.security;

import com.pulseops.dto.Accounts.Registration;
import com.pulseops.entity.*;
import com.pulseops.repository.UserRepository;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Configuration
public class FirstAdmin {
    @Bean
    ApplicationRunner createAdmin(UserRepository users, BCryptPasswordEncoder passwords,
            Validator validator, @Value("${app.admin.email}") String email,
            @Value("${app.admin.password}") String password) {
        return args -> {
            if (users.existsByRole(Role.ADMIN)) return;
            var details = new Registration("Admin", email, password);
            if (!validator.validate(details).isEmpty() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalArgumentException("Check ADMIN_EMAIL and ADMIN_PASSWORD");
            }
            User admin = new User("Admin", email, passwords.encode(password));
            admin.changeRole(Role.ADMIN);
            users.save(admin);
        };
    }
}
