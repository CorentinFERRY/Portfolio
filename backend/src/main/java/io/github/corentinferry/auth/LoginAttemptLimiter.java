package io.github.corentinferry.auth;

import io.github.corentinferry.config.LoginLimitProperties;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Global limit on login attempts (ADR 0013): a fixed window anchored on its
 * first counted failure. Time is read from the injected Clock only, so tests
 * can move it to a window boundary.
 *
 * <p>One counter for the whole application, in memory: a single instance,
 * reset by a restart (LIMITE of ADR 0013).
 */
@Service
public class LoginAttemptLimiter {

	private final int failureLimit;
	private final Duration window;
	private final Clock clock;

	private int failures;
	private Instant windowStart;

	public LoginAttemptLimiter(LoginLimitProperties properties, Clock clock) {
		this.failureLimit = properties.failureLimit();
		this.window = properties.window();
		this.clock = clock;
	}

	/**
	 * Reserves one attempt, counted as a failure until a success resets the
	 * counter. False when the limit is reached: the attempt is refused and not
	 * counted. Check and count are one synchronized step, so concurrent
	 * attempts cannot both take the last place.
	 */
	public synchronized boolean tryAcquire() {
		Instant now = clock.instant();
		if (windowStart != null && !now.isBefore(windowStart.plus(window))) {
			failures = 0;
			windowStart = null;
		}
		// A refused attempt changes nothing: the block ends with the window.
		if (failures >= failureLimit) {
			return false;
		}
		if (failures == 0) {
			windowStart = now;
		}
		failures++;
		return true;
	}

	/** A successful login resets the counter (R14): its own reserved attempt included. */
	public synchronized void recordSuccess() {
		failures = 0;
		windowStart = null;
	}

	/** The length of a block, announced as Retry-After: fixed, so it tells nothing of the counter (R6). */
	public Duration window() {
		return window;
	}
}
