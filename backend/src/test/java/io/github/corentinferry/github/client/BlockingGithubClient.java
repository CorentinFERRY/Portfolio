package io.github.corentinferry.github.client;

import io.github.corentinferry.github.model.GithubRepository;

import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Test double whose calls block until the test allows them. Tests drive the
 * order of events with permits instead of sleeps, so no assertion depends on
 * how fast a thread runs.
 */
public final class BlockingGithubClient implements GithubApiClient {

	private static final long GUARD_SECONDS = 30;
	private static final int RELEASE_ALL_PERMITS = 1_000;

	private final List<GithubRepository> repositories;
	private final Semaphore allowed = new Semaphore(0);
	private final Semaphore started = new Semaphore(0);
	private final AtomicInteger calls = new AtomicInteger();
	private final Queue<RuntimeException> failures = new ConcurrentLinkedQueue<>();

	public BlockingGithubClient(List<GithubRepository> repositories) {
		this.repositories = List.copyOf(repositories);
	}

	@Override
	public List<GithubRepository> listPublicRepositories() {
		calls.incrementAndGet();
		started.release();
		try {
			if (!allowed.tryAcquire(GUARD_SECONDS, TimeUnit.SECONDS)) {
				throw new IllegalStateException("call was never allowed");
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("call was interrupted");
		}
		RuntimeException failure = failures.poll();
		if (failure != null) {
			throw failure;
		}
		return repositories;
	}

	public void allowOneCall() {
		allowed.release();
	}

	public void allowOneCallToFail(RuntimeException failure) {
		failures.add(failure);
		allowed.release();
	}

	public void allowAllCalls() {
		allowed.release(RELEASE_ALL_PERMITS);
	}

	public void awaitStartedCalls(int count) throws InterruptedException {
		if (!started.tryAcquire(count, GUARD_SECONDS, TimeUnit.SECONDS)) {
			throw new AssertionError("expected " + count + " started calls, saw " + calls.get());
		}
	}

	public int calls() {
		return calls.get();
	}
}
