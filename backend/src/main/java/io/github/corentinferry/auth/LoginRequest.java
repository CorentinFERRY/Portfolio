package io.github.corentinferry.auth;

import java.nio.charset.StandardCharsets;

/**
 * Body of POST /api/auth/login. Validated by hand rather than with Bean
 * Validation: a rejected body must get the same answer as a wrong password,
 * not a 400 listing the constraint that failed.
 */
public record LoginRequest(String username, String password) {

	// BCrypt reads only the first 72 bytes: beyond, two passwords sharing that
	// prefix would both match. The limit is on UTF-8 bytes, not characters.
	private static final int MAX_PASSWORD_BYTES = 72;

	/** Whether the body can hold valid credentials at all. */
	boolean isWellFormed() {
		return username != null && !username.isEmpty()
				&& password != null && !password.isEmpty()
				&& password.getBytes(StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES;
	}

	@Override
	public String toString() {
		return "LoginRequest[username=" + username + ", password=[REDACTED]]";
	}
}
