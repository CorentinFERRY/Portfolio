package io.github.corentinferry.auth;

import io.github.corentinferry.config.LoginLimitProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R10 of slice 9b: checking and counting an attempt is one atomic step. All
 * threads wait on one latch and are released together, so that a check and
 * an increment done separately (MR10) let more attempts through than the
 * limit. Repeated: a race does not show on every run (LIMITE of ADR 0013).
 */
class LoginAttemptLimiterConcurrencyTest {

	private static final int THREADS = 64;
	private static final int MAX_FAILURES = 10;
	private static final long TIMEOUT_SECONDS = 10;

	private final ExecutorService pool = Executors.newFixedThreadPool(THREADS);

	@AfterEach
	void stopPool() {
		pool.shutdownNow();
	}

	@RepeatedTest(20)
	void concurrentAttemptsGetExactlyTheLimit() throws Exception {
		LoginAttemptLimiter limiter = new LoginAttemptLimiter(
				new LoginLimitProperties(String.valueOf(MAX_FAILURES), "15"),
				new MutableClock(Instant.parse("2001-02-03T04:05:06Z")));
		CountDownLatch ready = new CountDownLatch(THREADS);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Boolean>> attempts = new ArrayList<>();
		for (int i = 0; i < THREADS; i++) {
			attempts.add(pool.submit(() -> {
				ready.countDown();
				start.await();
				return limiter.tryAcquire();
			}));
		}
		assertTrue(ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "threads not ready in time");

		start.countDown();

		int allowed = 0;
		int refused = 0;
		for (Future<Boolean> attempt : attempts) {
			if (attempt.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
				allowed++;
			} else {
				refused++;
			}
		}
		assertEquals(MAX_FAILURES, allowed, "allowed attempts");
		assertEquals(THREADS - MAX_FAILURES, refused, "refused attempts");
	}
}
