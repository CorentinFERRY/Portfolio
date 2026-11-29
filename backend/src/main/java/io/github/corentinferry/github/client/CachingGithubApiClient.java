package io.github.corentinferry.github.client;

import com.github.benmanes.caffeine.cache.AsyncCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import io.github.corentinferry.github.GithubProperties;
import io.github.corentinferry.github.exception.GithubUnavailableException;
import io.github.corentinferry.github.model.GithubRepository;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class CachingGithubApiClient implements GithubApiClient {

	// Internal messages for logs only: the advice never returns them to the client.
	private static final String LOAD_TIMEOUT_MESSAGE = "Load timeout";
	private static final String LOAD_INTERRUPTED_MESSAGE = "Load interrupted";
	private static final String LOAD_REJECTED_MESSAGE = "Load rejected";

	private final GithubApiClient delegate;
	private final GithubProperties properties;
	private final AsyncCache<String, List<GithubRepository>> cache;

	/**
	 * The executor runs the loads; there is deliberately no default, so no caller
	 * can fall back to ForkJoinPool.commonPool().
	 */
	public CachingGithubApiClient(GithubApiClient delegate, GithubProperties properties,
			Ticker ticker, Executor executor) {
		this.delegate = delegate;
		this.properties = properties;
		this.cache = Caffeine.newBuilder()
				.maximumSize(properties.getCacheMaximumSize())
				.expireAfterWrite(Duration.ofMillis(properties.getCacheTtlMs()))
				.ticker(ticker)
				.executor(executor)
				.buildAsync();
	}

	/**
	 * Waits at most {@code github.load-timeout-ms} for the shared load. On timeout
	 * the load is neither cancelled nor evicted: cancelling would not stop the HTTP
	 * call, and evicting would make every later caller start another GitHub call.
	 * Later callers join the same load, and a late success fills the cache.
	 */
	@Override
	public List<GithubRepository> listPublicRepositories() {
		CompletableFuture<List<GithubRepository>> loaded;
		try {
			loaded = cache.get(properties.getOwner(),
					(key, loadingExecutor) -> CompletableFuture.supplyAsync(
							() -> List.copyOf(delegate.listPublicRepositories()), loadingExecutor));
		} catch (RejectedExecutionException e) {
			throw new GithubUnavailableException(LOAD_REJECTED_MESSAGE);
		}
		try {
			return loaded.get(properties.getLoadTimeoutMs(), TimeUnit.MILLISECONDS);
		} catch (ExecutionException e) {
			if (e.getCause() instanceof RuntimeException cause) {
				throw cause;
			}
			throw new CompletionException(e.getCause());
		} catch (TimeoutException e) {
			throw new GithubUnavailableException(LOAD_TIMEOUT_MESSAGE);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new GithubUnavailableException(LOAD_INTERRUPTED_MESSAGE);
		}
	}
}
