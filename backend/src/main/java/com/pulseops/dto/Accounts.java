package com.pulseops.dto;

import com.pulseops.entity.Role;
import com.pulseops.entity.User;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

// Request and response objects keep the password hash out of every API response.
public class Accounts {
    public record Registration(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 72) String password
    ) {}

    public record Login(@NotBlank @Size(max = 254) String email,
                        @NotBlank @Size(max = 72) String password) {}

    public record ChangeRole(@NotNull Role role) {}

    public record Profile(Long id, String name, String email, Role role) {
        public static Profile from(User user) {
            return new Profile(user.getId(), user.getName(), user.getEmail(), user.getRole());
        }
    }

    public record Session(String token, Instant expiresAt, Profile user) {}
    public record Users(List<Profile> users, int page, long total) {}
}
