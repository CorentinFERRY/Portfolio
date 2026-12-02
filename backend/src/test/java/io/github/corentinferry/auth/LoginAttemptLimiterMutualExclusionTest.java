package io.github.corentinferry.auth;

import io.github.corentinferry.config.LoginLimitProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R10 of slice 9b, deterministic part: tryAcquire() is mutually exclusive.
 * The first call is held inside the clock, so it is inside tryAcquire(); a
 * second call must then wait for the lock instead of running through.
 *
 * <p>This proves the exclusion that makes check and count atomic, not the
 * count itself: LoginAttemptLimiterConcurrencyTest stays the end-to-end
 * proof, with its LIMITE (a race does not show on every run).
 */
class LoginAttemptLimiterMutualExclusionTest {

	private static final Duration TIMEOUT = Duration.ofSeconds(5);
	private static final Set<Thread.State> PARKED_OR_DONE =
			Set.of(Thread.State.BLOCKED, Thread.State.WAITING, Thread.State.TERMINATED);

	@Test
	void secondCallWaitsWhileTheFirstIsInsideTryAcquire() throws Exception {
		BlockingFirstCallClock clock = new BlockingFirstCallClock(Instant.parse("2001-02-03T04:05:06Z"));
		LoginAttemptLimiter limiter = new LoginAttemptLimiter(new LoginLimitProperties("3", "15"), clock);
		AtomicReference<Throwable> callerFailure = new AtomicReference<>();
		Thread first = caller("limiter-first-call", limiter, callerFailure);
		Thread second = caller("limiter-second-call", limiter, callerFailure);
		try {
			first.start();
			assertTrue(clock.awaitEntered(), "the first call never reached the clock");

			second.start();
			Thread.State state = awaitParkedOrTerminated(second);
			assertNotEquals(Thread.State.TERMINATED, state,
					"the second call ran through while the first was still inside tryAcquire()");

			clock.release();
			first.join(TIMEOUT.toMillis());
			second.join(TIMEOUT.toMillis());
			assertFalse(first.isAlive(), "the first call did not finish");
			assertFalse(second.isAlive(), "the second call did not finish");
			assertNull(callerFailure.get(), "a call threw an exception");
		} finally {
			clock.release();
			stop(first);
			stop(second);
		}
	}

	private static Thread caller(String name, LoginAttemptLimiter limiter, AtomicReference<Throwable> failure) {
		return new Thread(() -> {
			try {
				limiter.tryAcquire();
			} catch (Throwable e) {
				failure.compareAndSet(null, e);
			}
		}, name);
	}

	/** Polls the state, without a fixed wait, until the thread parks or ends. */
	private static Thread.State awaitParkedOrTerminated(Thread thread) throws InterruptedException {
		long deadline = System.nanoTime() + TIMEOUT.toNanos();
		while (System.nanoTime() < deadline) {
			Thread.State state = thread.getState();
			if (PARKED_OR_DONE.contains(state)) {
				return state;
			}
			Thread.sleep(1);
		}
		return fail("the second call neither waited nor finished within " + TIMEOUT + ": " + thread.getState());
	}

	private static void stop(Thread thread) throws InterruptedException {
		if (thread.getState() == Thread.State.NEW) {
			return;
		}
		thread.join(TIMEOUT.toMillis());
		if (thread.isAlive()) {
			thread.interrupt();
			thread.join(TIMEOUT.toMillis());
		}
	}

	/** Holds the first caller of instant() until released; later callers return at once. */
	private static final class BlockingFirstCallClock extends Clock {

		private final Instant now;
		private final AtomicBoolean firstCall = new AtomicBoolean(true);
		private final CountDownLatch entered = new CountDownLatch(1);
		private final CountDownLatch released = new CountDownLatch(1);

		BlockingFirstCallClock(Instant now) {
			this.now = now;
		}

		@Override
		public Instant instant() {
			if (firstCall.compareAndSet(true, false)) {
				entered.countDown();
				try {
					released.await();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException("interrupted while held in the clock");
				}
			}
			return now;
		}

		boolean awaitEntered() throws InterruptedException {
			return entered.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
		}

		void release() {
			released.countDown();
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			throw new UnsupportedOperationException("BlockingFirstCallClock stays in UTC");
		}
	}
}
