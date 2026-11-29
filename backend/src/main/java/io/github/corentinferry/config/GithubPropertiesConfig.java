package io.github.corentinferry.config;

import com.github.benmanes.caffeine.cache.Ticker;
import io.github.corentinferry.github.GithubProperties;
import io.github.corentinferry.github.client.CachingGithubApiClient;
import io.github.corentinferry.github.client.DefaultGithubApiClient;
import io.github.corentinferry.github.client.GithubApiClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableConfigurationProperties(GithubProperties.class)
public class GithubPropertiesConfig {

	private static final String LOAD_THREAD_NAME_PREFIX = "github-load-";
	// Lets an interrupted load that is not stuck in a socket read finish, without holding shutdown
	// for the 10 s read timeout or the 130 s worst case of ten pages.
	private static final long LOAD_SHUTDOWN_AWAIT_MILLIS = 2_000;

	/**
	 * Dedicated, bounded pool for GitHub loads, so a slow GitHub can never occupy
	 * ForkJoinPool.commonPool(). Spring manages its start and shutdown.
	 */
	@Bean
	public ThreadPoolTaskExecutor githubLoadExecutor(GithubProperties properties) {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(properties.getLoadPoolSize());
		executor.setMaxPoolSize(properties.getLoadPoolSize());
		executor.setQueueCapacity(properties.getLoadQueueCapacity());
		executor.setThreadNamePrefix(LOAD_THREAD_NAME_PREFIX);
		executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
		executor.setWaitForTasksToCompleteOnShutdown(false);
		executor.setAwaitTerminationMillis(LOAD_SHUTDOWN_AWAIT_MILLIS);
		return executor;
	}

	@Bean
	public GithubApiClient githubApiClient(GithubProperties properties, ThreadPoolTaskExecutor githubLoadExecutor) {
		return new CachingGithubApiClient(new DefaultGithubApiClient(properties), properties,
				Ticker.systemTicker(), githubLoadExecutor);
	}
}
