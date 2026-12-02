package io.github.corentinferry.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Bounds of the login attempt limiter (ADR 0013, Q2 and Q12).
 *
 * <p>The values are bound as strings and parsed here, as in
 * AdminAuthProperties: a conversion done by the binder would repeat the
 * rejected value in its message. This record is the only source of the
 * defaults: application.yml maps the environment variables without a default
 * of its own, so an unset variable arrives empty and takes the default here.
 */
@ConfigurationProperties(prefix = "portfolio.auth.login-limit")
public record LoginLimitProperties(String maxFailures, String windowMinutes) {

	private static final int DEFAULT_MAX_FAILURES = 3;
	// Below 3, a single typo locks the admin out; above 100, the limit no longer slows guessing.
	private static final int MIN_MAX_FAILURES = 3;
	private static final int MAX_MAX_FAILURES = 100;
	private static final int DEFAULT_WINDOW_MINUTES = 15;
	private static final int MIN_WINDOW_MINUTES = 1;
	private static final int MAX_WINDOW_MINUTES = 60;

	public LoginLimitProperties {
		maxFailures = checked(maxFailures, DEFAULT_MAX_FAILURES, MIN_MAX_FAILURES, MAX_MAX_FAILURES,
				"portfolio.auth.login-limit.max-failures");
		windowMinutes = checked(windowMinutes, DEFAULT_WINDOW_MINUTES, MIN_WINDOW_MINUTES, MAX_WINDOW_MINUTES,
				"portfolio.auth.login-limit.window-minutes");
	}

	/** Failed attempts counted in one window; the next attempt is refused. */
	public int failureLimit() {
		return Integer.parseInt(maxFailures);
	}

	/** Length of the fixed window, anchored on its first counted failure. */
	public Duration window() {
		return Duration.ofMinutes(Integer.parseInt(windowMinutes));
	}

	/** The value in canonical form, or the default when it is unset or empty. */
	private static String checked(String value, int defaultValue, int min, int max, String name) {
		if (value == null || value.isBlank()) {
			return String.valueOf(defaultValue);
		}
		int parsed;
		try {
			parsed = Integer.parseInt(value);
		} catch (NumberFormatException e) {
			// Not chained: the parser's message repeats the rejected value.
			throw outOfBounds(name, min, max);
		}
		if (parsed < min || parsed > max) {
			throw outOfBounds(name, min, max);
		}
		return String.valueOf(parsed);
	}

	private static IllegalStateException outOfBounds(String name, int min, int max) {
		return new IllegalStateException(name + " must be an integer between " + min + " and " + max);
	}
}
