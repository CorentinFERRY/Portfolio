package io.github.corentinferry.auth;

import io.github.corentinferry.config.LoginLimitProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R2, R9 and R16 of slice 9b: the fixed window of the login attempt limiter,
 * driven by a clock the test moves to the second.
 *
 * <p>The start is far from the real time on purpose: a limiter reading
 * Instant.now() instead of its Clock (MR9) cannot see the clock move, and
 * stays blocked where these tests expect a new window.
 */
class LoginAttemptLimiterTest {

	private static final int MAX_FAILURES = 3;
	private static final Duration WINDOW = Duration.ofMinutes(15);
	private static final Instant START = Instant.parse("2001-02-03T04:05:06Z");

	private final MutableClock clock = new MutableClock(START);
	private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(
			new LoginLimitProperties(String.valueOf(MAX_FAILURES), String.valueOf(WINDOW.toMinutes())), clock);

	// R2: one second before the end of the window, the block still holds.
	@Test
	void blockHoldsOneSecondBeforeTheEndOfTheWindow() {
		exhaust(limiter);

		clock.set(START.plus(WINDOW).minusSeconds(1));

		assertFalse(limiter.tryAcquire(), "attempt at start + W - 1 s must be refused");
	}

	// R2: at the end of the window the counter restarts, for a full new window.
	@Test
	void counterRestartsAtTheEndOfTheWindow() {
		exhaust(limiter);

		clock.set(START.plus(WINDOW));

		exhaust(limiter);
		assertFalse(limiter.tryAcquire(), "the new window must block again after its own limit");
	}

	// R2: the window starts at the first counted failure, not at the last one.
	@Test
	void windowIsAnchoredOnTheFirstCountedFailure() {
		assertTrue(limiter.tryAcquire(), "attempt 1 at start");
		clock.set(START.plus(Duration.ofMinutes(10)));
		assertTrue(limiter.tryAcquire(), "attempt 2 at start + 10 min");
		assertTrue(limiter.tryAcquire(), "attempt 3 at start + 10 min");

		clock.set(START.plus(WINDOW).minusSeconds(1));
		assertFalse(limiter.tryAcquire(), "attempt at start + W - 1 s must be refused");

		clock.set(START.plus(WINDOW));
		assertTrue(limiter.tryAcquire(), "attempt at start + W opens a new window");
	}

	// R2: a window that ends below the limit does not carry its failures over.
	@Test
	void failuresBelowTheLimitExpireWithTheirWindow() {
		assertTrue(limiter.tryAcquire(), "attempt 1");
		assertTrue(limiter.tryAcquire(), "attempt 2");

		clock.set(START.plus(WINDOW));

		exhaust(limiter);
		assertFalse(limiter.tryAcquire(), "attempt after the limit of the new window must be refused");
	}

	// R16: refused attempts during the block neither count nor restart the window.
	@Test
	void refusedAttemptsDoNotExtendTheBlock() {
		exhaust(limiter);

		clock.set(START.plus(Duration.ofMinutes(1)));
		assertFalse(limiter.tryAcquire(), "attempt at start + 1 min must be refused");
		clock.set(START.plus(WINDOW).minusSeconds(1));
		assertFalse(limiter.tryAcquire(), "attempt at start + W - 1 s must be refused");

		clock.set(START.plus(WINDOW));
		assertTrue(limiter.tryAcquire(), "the block must end at start + W, whatever was refused during it");
	}

	// R9: wired by Spring, the limiter reads the Clock bean of the context.
	@Test
	void limiterBeanReadsTheClockBeanOfTheContext() {
		new ApplicationContextRunner()
				.withUserConfiguration(LimiterWithMutableClock.class)
				.withPropertyValues(
						"portfolio.auth.login-limit.max-failures=" + MAX_FAILURES,
						"portfolio.auth.login-limit.window-minutes=" + WINDOW.toMinutes())
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					LoginAttemptLimiter bean = context.getBean(LoginAttemptLimiter.class);
					MutableClock contextClock = context.getBean(MutableClock.class);

					exhaust(bean);
					assertFalse(bean.tryAcquire(), "attempt after the limit must be refused");

					contextClock.advance(WINDOW);
					assertTrue(bean.tryAcquire(), "moving the Clock bean by W must open a new window");
				});
	}

	private static void exhaust(LoginAttemptLimiter limiter) {
		for (int attempt = 1; attempt <= MAX_FAILURES; attempt++) {
			assertTrue(limiter.tryAcquire(), "attempt " + attempt + " of " + MAX_FAILURES + " must be allowed");
		}
	}

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(LoginLimitProperties.class)
	@Import({MutableClockConfig.class, LoginAttemptLimiter.class})
	static class LimiterWithMutableClock {
	}
}
