package io.github.corentinferry.auth;

import io.github.corentinferry.config.LoginLimitProperties;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R14 of slice 9b, at the level of the limiter: a success resets the
 * counter, so N new attempts fit after it, and not one more. The clock never
 * moves: only the reset can free the places.
 */
class LoginAttemptLimiterResetTest {

	private static final int MAX_FAILURES = 3;

	private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(
			new LoginLimitProperties(String.valueOf(MAX_FAILURES), "15"),
			new MutableClock(Instant.parse("2001-02-03T04:05:06Z")));

	@Test
	void successFreesEveryPlaceOfTheWindow() {
		for (int attempt = 1; attempt <= MAX_FAILURES; attempt++) {
			assertTrue(limiter.tryAcquire(), "attempt " + attempt + " before the success");
		}

		limiter.recordSuccess();

		for (int attempt = 1; attempt <= MAX_FAILURES; attempt++) {
			assertTrue(limiter.tryAcquire(), "attempt " + attempt + " after the success");
		}
		assertFalse(limiter.tryAcquire(), "attempt N + 1 after the success must be refused");
	}
}
