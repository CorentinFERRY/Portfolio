package io.github.corentinferry.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A clock that a test moves by hand, to reach a window boundary to the second
 * without waiting. Thread-safe: server threads read it while the test moves it.
 */
public final class MutableClock extends Clock {

	private final AtomicReference<Instant> now;

	public MutableClock(Instant start) {
		now = new AtomicReference<>(start);
	}

	@Override
	public Instant instant() {
		return now.get();
	}

	@Override
	public ZoneId getZone() {
		return ZoneOffset.UTC;
	}

	/** Not supported: a copy in another zone would stop following this clock. */
	@Override
	public Clock withZone(ZoneId zone) {
		throw new UnsupportedOperationException("MutableClock stays in UTC");
	}

	public void set(Instant instant) {
		now.set(instant);
	}

	public void advance(Duration duration) {
		now.updateAndGet(current -> current.plus(duration));
	}
}
