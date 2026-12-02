package io.github.corentinferry.auth;

import java.time.Duration;

/**
 * The outcome of a login attempt (ADR 0013, Q8), which the controller turns
 * into 204, 401 or 429. Sealed, so that a switch over it must handle each case.
 */
public sealed interface LoginOutcome {

	/** Valid credentials: the admin username, for the token. */
	record Success(String username) implements LoginOutcome {
	}

	/** Unknown user, wrong password or malformed field, never told apart. */
	record InvalidCredentials() implements LoginOutcome {
	}

	/** The limit is reached; the credentials were not checked. */
	record TooManyAttempts(Duration retryAfter) implements LoginOutcome {
	}
}
