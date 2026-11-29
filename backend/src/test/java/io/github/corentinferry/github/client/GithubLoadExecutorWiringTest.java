package io.github.corentinferry.github.client;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ActiveProfiles("test")
@SpringBootTest
class GithubLoadExecutorWiringTest {

	private static final String REPOS_PATH = "/users/testowner/repos";
	private static final String LOAD_LOG_PREFIX = "Listing public repositories";
	private static final WireMockServer SERVER = new WireMockServer(wireMockConfig().dynamicPort());

	static {
		SERVER.start();
	}

	@Autowired
	private ApplicationContext context;

	@DynamicPropertySource
	static void configureGithubProperties(DynamicPropertyRegistry registry) {
		registry.add("github.api-base-url", () -> "http://localhost:" + SERVER.port());
		registry.add("github.owner", () -> "testowner");
		registry.add("github.token", () -> "test-token");
		registry.add("github.load-timeout-ms", () -> "10000");
		registry.add("github.load-pool-size", () -> "3");
		registry.add("github.load-queue-capacity", () -> "4");
	}

	@AfterAll
	static void stopServer() {
		SERVER.stop();
	}

	@Test
	void dedicatedLoadExecutorIsConfiguredFromProperties() {
		assertTrue(context.containsBean("githubLoadExecutor"), "githubLoadExecutor bean is missing");
		ThreadPoolTaskExecutor executor = context.getBean("githubLoadExecutor", ThreadPoolTaskExecutor.class);

		assertEquals(3, executor.getCorePoolSize());
		assertEquals(3, executor.getMaxPoolSize());
		assertEquals(4, executor.getQueueCapacity());
		assertEquals("github-load-", executor.getThreadNamePrefix());
	}

	@Test
	void loadRunsOnDedicatedExecutorThread() {
		SERVER.stubFor(get(urlPathEqualTo(REPOS_PATH))
				.willReturn(aResponse().withStatus(200)
						.withHeader("Content-Type", "application/json")
						.withBody("[]")));
		Logger clientLogger = (Logger) LoggerFactory.getLogger(DefaultGithubApiClient.class);
		Level previousLevel = clientLogger.getLevel();
		ThreadRecordingAppender appender = new ThreadRecordingAppender();
		appender.start();
		clientLogger.setLevel(Level.DEBUG);
		clientLogger.addAppender(appender);
		try {
			context.getBean(GithubApiClient.class).listPublicRepositories();
		} finally {
			clientLogger.detachAppender(appender);
			clientLogger.setLevel(previousLevel);
			appender.stop();
		}

		assertFalse(appender.loadThreadNames.isEmpty(),
				"no load log captured from DefaultGithubApiClient: the load thread cannot be observed");
		assertEquals(1, appender.loadThreadNames.size(), "expected one load, saw " + appender.loadThreadNames);
		String loadThread = appender.loadThreadNames.getFirst();
		assertTrue(loadThread.startsWith("github-load-"), "load ran on " + loadThread);
	}

	@Test
	void applicationTaskExecutorIsNotCreatedOnceLoadExecutorIsDefined() {
		assertFalse(context.containsBean("applicationTaskExecutor"),
				"Boot created applicationTaskExecutor alongside the GitHub load executor");
	}

	/** Reads the thread name inside append, which runs on the logging thread. */
	private static final class ThreadRecordingAppender extends AppenderBase<ILoggingEvent> {

		private final List<String> loadThreadNames = new CopyOnWriteArrayList<>();

		@Override
		protected void append(ILoggingEvent event) {
			String message = event.getFormattedMessage();
			if (message != null && message.startsWith(LOAD_LOG_PREFIX)) {
				loadThreadNames.add(Thread.currentThread().getName());
			}
		}
	}
}
