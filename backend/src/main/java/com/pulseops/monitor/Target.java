package com.pulseops.monitor;

import jakarta.validation.constraints.*;

public record Target(
    @NotBlank @Size(max=100) String name,
    @NotBlank @Size(max=2048) String url,
    @NotNull @Pattern(regexp="GET|HEAD") String method,
    @Min(100) @Max(599) int expectedStatus,
    @Min(30) @Max(86400) int intervalSec,
    @Min(100) @Max(60000) int timeoutMs,
    boolean isPublic, boolean active
) {}
