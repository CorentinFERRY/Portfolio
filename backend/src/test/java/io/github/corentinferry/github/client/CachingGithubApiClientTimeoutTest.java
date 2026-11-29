package io.github.corentinferry.github.client;

import com.github.benmanes.caffeine.cache.Ticker;
import io.github.corentinferry.github.GithubProperties;
import io.github.corentinferry.github.exception.GithubUnavailableException;
import io.github.corentinferry.github.model.GithubRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The guard only fails a test whose wait is unbounded: CompletableFuture.join
 * ignores interrupts, so a preemptive guard is the only way to turn a hang into
 * an assertion failure. Load completion is observed through the single-thread
 * load executor (FIFO), never through elapsed time.
 */
class CachingGithubApiClientTimeoutTest {

	private static final Duration GUARD = Duration.ofSeconds(10);
	private static final int SHORT_LOAD_TIMEOUT_MS = 50;
	private static final int GENEROUS_LOAD_TIMEOUT_MS = 10_000;
	private static final int CALLERS = 8;
	private static final String LOAD_TIMEOUT_MESSAGE = "Load timeout";
	private static final List<GithubRepository> REPOSITORIES = List.of(new GithubRepository(1L, "repo-one",
			"description", "https://example.invalid/repo-one", null, "Java", List.of(), 1, false, false, null));

	private BlockingGithubClient delegate;
	private ThreadPoolTaskExecutor loadExecutor;
	private ExecutorService callerPool;

	@BeforeEach
	void setUp() {
		delegate = new BlockingGithubClient(REPOSITORIES);
		loadExecutor = executor(1, 10);
		callerPool = Executors.newFixedThreadPool(CALLERS);
	}

	@AfterEach
	void tearDown() {
		delegate.allowAllCalls();
		callerPool.shutdownNow();
		loadExecutor.shutdown();
	}

	@Test
	void waitBeyondTimeoutRaisesUnavailableWithTimeoutMessage() {
		GithubApiClient client = client(SHORT_LOAD_TIMEOUT_MS, loadExecutor);

		GithubUnavailableException failure = assertTimeoutPreemptively(GUARD,
				() -> assertThrows(GithubUnavailableException.class, client::listPublicRepositories));

		assertEquals(LOAD_TIMEOUT_MESSAGE, failure.getMessage());
	}

	@Test
	void timedOutCallersShareOneLoad() throws Exception {
		GithubApiClient client = client(SHORT_LOAD_TIMEOUT_MS, loadExecutor);
		CountDownLatch ready = new CountDownLatch(CALLERS);
		CountDownLatch start = new CountDownLatch(1);
		Callable<List<GithubRepository>> call = () -> {
			ready.countDown();
			if (!start.await(GUARD.toSeconds(), TimeUnit.SECONDS)) {
				throw new IllegalStateException("start latch was not released");
			}
			return client.listPublicRepositories();
		};
		List<Future<List<GithubRepository>>> futures = new ArrayList<>();
		for (int i = 0; i < CALLERS; i++) {
			futures.add(callerPool.submit(call));
		}
		assertTrue(ready.await(GUARD.toSeconds(), TimeUnit.SECONDS));
		start.countDown();

		assertTimeoutPreemptively(GUARD, () -> {
			for (Future<List<GithubRepository>> future : futures) {
				ExecutionException failure = assertThrows(ExecutionException.class, future::get);
				assertEquals(GithubUnavailableException.class, failure.getCause().getClass());
			}
		});
		delegate.allowAllCalls();
		awaitQueuedLoads();
		assertEquals(1, delegate.calls());
	}

	@Test
	void lateSuccessAfterTimeoutIsCached() throws Exception {
		GithubApiClient client = client(SHORT_LOAD_TIMEOUT_MS, loadExecutor);
		assertTimeoutPreemptively(GUARD,
				() -> assertThrows(GithubUnavailableException.class, client::listPublicRepositories));

		delegate.allowOneCall();
		awaitQueuedLoads();

		List<GithubRepository> cached = assertTimeoutPreemptively(GUARD,
				() -> assertDoesNotThrow(client::listPublicRepositories));
		assertEquals(REPOSITORIES, cached);
		assertEquals(1, delegate.calls());
	}

	@Test
	void lateFailureAfterTimeoutIsRetried() throws Exception {
		GithubApiClient client = client(SHORT_LOAD_TIMEOUT_MS, loadExecutor);
		assertTimeoutPreemptively(GUARD,
				() -> assertThrows(GithubUnavailableException.class, client::listPublicRepositories));

		delegate.allowOneCallToFail(new GithubUnavailableException("late failure"));
		awaitQueuedLoads();
		assertTimeoutPreemptively(GUARD,
				() -> assertThrows(GithubUnavailableException.class, client::listPublicRepositories));
		delegate.awaitStartedCalls(2);
		assertEquals(2, delegate.calls());

		delegate.allowOneCall();
		awaitQueuedLoads();
		List<GithubRepository> retried = assertTimeoutPreemptively(GUARD,
				() -> assertDoesNotThrow(client::listPublicRepositories));
		assertEquals(REPOSITORIES, retried);
		assertEquals(2, delegate.calls());
	}

	@Test
	void interruptedWaitRestoresFlagAndRaisesUnavailable() {
		GithubApiClient client = client(GENEROUS_LOAD_TIMEOUT_MS, loadExecutor);

		boolean flagAfterCall = assertTimeoutPreemptively(GUARD, () -> {
			Thread.currentThread().interrupt();
			assertThrows(GithubUnavailableException.class, client::listPublicRepositories);
			return Thread.interrupted();
		});

		assertTrue(flagAfterCall, "interrupt flag must be restored");
	}

	@Test
	void rejectedLoadRaisesUnavailableAndIsNotKeptInCache() throws Exception {
		ThreadPoolTaskExecutor saturated = executor(1, 1);
		CountDownLatch occupying = new CountDownLatch(1);
		CountDownLatch releaseOccupant = new CountDownLatch(1);
		try {
			Future<Boolean> occupant = saturated.submit(() -> {
				occupying.countDown();
				return releaseOccupant.await(GUARD.toSeconds(), TimeUnit.SECONDS);
			});
			assertTrue(occupying.await(GUARD.toSeconds(), TimeUnit.SECONDS));
			Future<Object> queued = saturated.submit(() -> null);
			GithubApiClient client = client(GENEROUS_LOAD_TIMEOUT_MS, saturated);

			assertTimeoutPreemptively(GUARD,
					() -> assertThrows(GithubUnavailableException.class, client::listPublicRepositories));
			assertEquals(0, delegate.calls());

			releaseOccupant.countDown();
			assertTrue(occupant.get(GUARD.toSeconds(), TimeUnit.SECONDS));
			queued.get(GUARD.toSeconds(), TimeUnit.SECONDS);
			delegate.allowOneCall();

			assertEquals(REPOSITORIES, assertTimeoutPreemptively(GUARD, client::listPublicRepositories));
			assertEquals(1, delegate.calls());
		} finally {
			releaseOccupant.countDown();
			saturated.shutdown();
		}
	}

	private GithubApiClient client(int loadTimeoutMs, Executor executor) {
		GithubProperties properties = new GithubProperties("test-token", "fictional-owner", "http://localhost:1",
				3000, 5000, 300_000, 100, loadTimeoutMs, 1, 10);
		return new CachingGithubApiClient(delegate, properties, Ticker.systemTicker(), executor);
	}

	private void awaitQueuedLoads() throws Exception {
		loadExecutor.submit(() -> null).get(GUARD.toSeconds(), TimeUnit.SECONDS);
	}

	private static ThreadPoolTaskExecutor executor(int poolSize, int queueCapacity) {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(poolSize);
		executor.setMaxPoolSize(poolSize);
		executor.setQueueCapacity(queueCapacity);
		executor.setThreadNamePrefix("test-load-");
		executor.initialize();
		return executor;
	}
}
