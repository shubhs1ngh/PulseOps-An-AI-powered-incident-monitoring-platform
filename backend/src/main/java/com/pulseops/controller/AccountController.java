package com.pulseops.controller;

import com.pulseops.dto.Accounts.*;
import com.pulseops.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AccountController {
    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Profile register(@Valid @RequestBody Registration request) {
        return accounts.register(request);
    }

    @PostMapping("/auth/login")
    public Session login(@Valid @RequestBody Login request) {
        return accounts.login(request);
    }

    @GetMapping("/auth/me")
    public Profile me(@AuthenticationPrincipal Jwt token) {
        return accounts.current(token);
    }

    @GetMapping("/users")
    public Users users(@RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "20") int size) {
        return accounts.list(page, size);
    }

    @PatchMapping("/users/{id}/role")
    public Profile role(@AuthenticationPrincipal Jwt token, @PathVariable long id,
                        @Valid @RequestBody ChangeRole request) {
        return accounts.changeRole(Long.parseLong(token.getSubject()), id, request.role());
    }
}
