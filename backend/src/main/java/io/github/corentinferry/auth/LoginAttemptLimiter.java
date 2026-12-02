package io.github.corentinferry.auth;

import io.github.corentinferry.config.LoginLimitProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

	private static final Logger LOG = LoggerFactory.getLogger(LoginAttemptLimiter.class);

	private final int failureLimit;
	private final Duration window;
	private final Clock clock;

	private int failures;
	private Instant windowStart;
	private boolean blockReported;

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
			blockReported = false;
		}
		// A refused attempt changes nothing: the block ends with the window.
		if (failures >= failureLimit) {
			reportBlockOnce();
			return false;
		}
		if (failures == 0) {
			windowStart = now;
		}
		failures++;
		return true;
	}

	/**
	 * One WARN per block, at its first refused attempt (ADR 0013, Q7): the
	 * N-th reserved place may still turn out a success, so only a refusal
	 * proves the block. Fixed text, configuration only: no username, password
	 * or address. Called inside tryAcquire, so that two simultaneous refusals
	 * cannot both report.
	 */
	private void reportBlockOnce() {
		if (!blockReported) {
			blockReported = true;
			LOG.warn("Login attempts blocked: limit of {} attempts per {} reached", failureLimit, window);
		}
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
