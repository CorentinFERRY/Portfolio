package io.github.corentinferry.controller;

import com.github.benmanes.caffeine.cache.Ticker;
import io.github.corentinferry.github.GithubProperties;
import io.github.corentinferry.github.client.BlockingGithubClient;
import io.github.corentinferry.github.client.CachingGithubApiClient;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.exception.GithubUnavailableException;
import io.github.corentinferry.selection.RepositorySelection;
import io.github.corentinferry.selection.RepositorySelectionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the real caching client, advice and filter chain over a GitHub double
 * that never answers until the test ends, so the 503 can only come from the
 * bounded wait.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class ProjectsEndpointLoadTimeoutTest {

	private static final Duration GUARD = Duration.ofSeconds(10);
	private static final int SHORT_LOAD_TIMEOUT_MS = 50;

	@TestConfiguration
	static class BlockingGithubConfiguration {

		@Bean
		BlockingGithubClient blockingGithubClient() {
			return new BlockingGithubClient(List.of());
		}

		@Bean
		@Primary
		GithubApiClient blockingCachingGithubApiClient(BlockingGithubClient delegate) {
			GithubProperties properties = new GithubProperties("test-token", "testowner", "https://api.github.com",
					3000, 5000, 300_000, 100, SHORT_LOAD_TIMEOUT_MS, 1, 10);
			return new CachingGithubApiClient(delegate, properties, Ticker.systemTicker(),
					Executors.newSingleThreadExecutor(runnable -> {
						Thread thread = new Thread(runnable, "test-load");
						thread.setDaemon(true);
						return thread;
					}));
		}
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private BlockingGithubClient delegate;

	@Autowired
	private RepositorySelectionRepository selectionRepository;

	@BeforeEach
	void selectOneProject() {
		selectionRepository.deleteAll();
		selectionRepository.save(new RepositorySelection(1L));
	}

	@AfterEach
	void releaseGithub() {
		delegate.allowAllCalls();
		selectionRepository.deleteAll();
	}

	@Test
	void loadTimeoutReturnsGeneric503WithoutInternalDetails() {
		MvcResult result = assertTimeoutPreemptively(GUARD, () -> mockMvc.perform(get("/api/projects"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(content().string("{\"error\":\"github_unavailable\"}"))
				.andReturn());

		String body = assertTimeoutPreemptively(GUARD, () -> result.getResponse().getContentAsString());
		for (String forbidden : List.of("Load timeout", "timeout", "Timeout",
				GithubUnavailableException.class.getSimpleName(), "test-token", "Authorization")) {
			assertFalse(body.contains(forbidden), "response body leaked " + forbidden + ": " + body);
		}
		assertNull(result.getResponse().getHeader("Retry-After"));
	}
}
