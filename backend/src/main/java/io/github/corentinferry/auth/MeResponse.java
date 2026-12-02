package io.github.corentinferry.auth;

/** Response body of GET /api/auth/me: the username only, never a raw claim. */
public record MeResponse(String username) {
}
