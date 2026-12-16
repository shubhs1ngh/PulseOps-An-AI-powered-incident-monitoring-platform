package com.pulseops.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Locale;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String email;

    @Column(name = "password_hash")
    private String passwordHash;

    // Store VIEWER as text so reordering the enum cannot change existing roles.
    @Enumerated(EnumType.STRING)
    private Role role = Role.VIEWER;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt = Instant.now();

    protected User() {
        // JPA uses this constructor to load a database row.
    }

    public User(String name, String email, String passwordHash) {
        this.name = name.trim();
        this.email = email.trim().toLowerCase(Locale.ROOT);
        this.passwordHash = passwordHash;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public void changeRole(Role role) { this.role = role; }
    public Role getRole() { return role; }
}
