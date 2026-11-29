package io.github.corentinferry.github.config;

import io.github.corentinferry.config.GithubPropertiesConfig;
import io.github.corentinferry.github.GithubProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class GithubLoadPropertiesStartupValidationTest {

	private static final String VALID_OWNER = "valid-owner";
	private static final String TOKEN_SENTINEL = "sentinel-token-5d8e21";
	private static final String TIMEOUT_MESSAGE = "github.load-timeout-ms must be between 1 and 60000";
	private static final String POOL_MESSAGE = "github.load-pool-size must be between 1 and 16";
	private static final String QUEUE_MESSAGE = "github.load-queue-capacity must be between 0 and 100";

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withUserConfiguration(GithubPropertiesConfig.class)
			.withInitializer(context -> {
				context.getEnvironment().getPropertySources()
						.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
				context.getEnvironment().getPropertySources()
						.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
			});

	private static Stream<Arguments> invalidLoadProperties() {
		return Stream.of(
				Arguments.of("github.load-timeout-ms=0", TIMEOUT_MESSAGE),
				Arguments.of("github.load-timeout-ms=-1", TIMEOUT_MESSAGE),
				Arguments.of("github.load-timeout-ms=60001", TIMEOUT_MESSAGE),
				Arguments.of("github.load-pool-size=0", POOL_MESSAGE),
				Arguments.of("github.load-pool-size=-1", POOL_MESSAGE),
				Arguments.of("github.load-pool-size=17", POOL_MESSAGE),
				Arguments.of("github.load-queue-capacity=-1", QUEUE_MESSAGE),
				Arguments.of("github.load-queue-capacity=101", QUEUE_MESSAGE));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("invalidLoadProperties")
	void invalidLoadPropertyStopsStartup(String property, String expectedMessage) {
		assertStartupFailsWith(expectedMessage, property);
	}

	@Test
	void boundaryLoadPropertiesBind() {
		assertStartsWith(1, 1, 0,
				"github.load-timeout-ms=1", "github.load-pool-size=1", "github.load-queue-capacity=0");
		assertStartsWith(60000, 16, 100,
				"github.load-timeout-ms=60000", "github.load-pool-size=16", "github.load-queue-capacity=100");
	}

	@Test
	void unsetLoadPropertiesFallBackToDefaults() {
		assertStartsWith(15000, 2, 10);
	}

	@Test
	void applicationYmlDeclaresLoadDefaults() {
		ApplicationContextRunner ymlRunner = new ApplicationContextRunner()
				.withInitializer(context -> {
					context.getEnvironment().getPropertySources()
							.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
					ConfigDataEnvironmentPostProcessor.applyTo(context.getEnvironment());
				});
		ymlRunner.run(context -> {
			assertEquals("15000", context.getEnvironment().getProperty("github.load-timeout-ms"));
			assertEquals("2", context.getEnvironment().getProperty("github.load-pool-size"));
			assertEquals("10", context.getEnvironment().getProperty("github.load-queue-capacity"));
		});
	}

	@Test
	void envVarGITHUB_LOAD_TIMEOUT_MSBoundViaSystemEnvironmentSource() {
		envRunnerWithSystemEnvironment(Map.of("GITHUB_LOAD_TIMEOUT_MS", "20000"))
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					assertEquals(20000, context.getBean(GithubProperties.class).getLoadTimeoutMs());
				});
	}

	@Test
	void envVarGITHUB_LOAD_POOL_SIZEBoundViaSystemEnvironmentSource() {
		envRunnerWithSystemEnvironment(Map.of("GITHUB_LOAD_POOL_SIZE", "4"))
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					assertEquals(4, context.getBean(GithubProperties.class).getLoadPoolSize());
				});
	}

	@Test
	void envVarGITHUB_LOAD_QUEUE_CAPACITYBoundViaSystemEnvironmentSource() {
		envRunnerWithSystemEnvironment(Map.of("GITHUB_LOAD_QUEUE_CAPACITY", "5"))
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					assertEquals(5, context.getBean(GithubProperties.class).getLoadQueueCapacity());
				});
	}

	private void assertStartsWith(int loadTimeoutMs, int loadPoolSize, int loadQueueCapacity, String... properties) {
		runner.withPropertyValues(requiredProperties())
				.withPropertyValues(properties)
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					GithubProperties bound = context.getBean(GithubProperties.class);
					assertEquals(loadTimeoutMs, bound.getLoadTimeoutMs());
					assertEquals(loadPoolSize, bound.getLoadPoolSize());
					assertEquals(loadQueueCapacity, bound.getLoadQueueCapacity());
				});
	}

	private void assertStartupFailsWith(String expectedMessage, String property) {
		runner.withPropertyValues(requiredProperties())
				.withPropertyValues(property)
				.run(context -> {
					Throwable failure = context.getStartupFailure();
					assertNotNull(failure, "context should have failed to start with " + property);
					Throwable rootCause = rootCauseOf(failure);
					assertEquals(IllegalStateException.class, rootCause.getClass());
					assertEquals(expectedMessage, rootCause.getMessage());
					for (String message : messagesOf(failure)) {
						assertFalse(message.contains(TOKEN_SENTINEL), "token sentinel leaked into a failure message");
					}
				});
	}

	private static String[] requiredProperties() {
		return new String[] {"github.owner=" + VALID_OWNER, "github.token=" + TOKEN_SENTINEL};
	}

	private ApplicationContextRunner envRunnerWithSystemEnvironment(Map<String, String> env) {
		return new ApplicationContextRunner()
				.withUserConfiguration(GithubPropertiesConfig.class)
				.withPropertyValues(requiredProperties())
				.withInitializer(context -> {
					ConfigDataEnvironmentPostProcessor.applyTo(context.getEnvironment());
					context.getEnvironment().getPropertySources()
							.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
					context.getEnvironment().getPropertySources()
							.addLast(new SystemEnvironmentPropertySource("systemEnvironment", new HashMap<>(env)));
				});
	}

	private static Throwable rootCauseOf(Throwable failure) {
		Throwable current = failure;
		while (current.getCause() != null) {
			current = current.getCause();
		}
		return current;
	}

	private static List<String> messagesOf(Throwable failure) {
		List<String> messages = new ArrayList<>();
		Throwable current = failure;
		while (current != null) {
			if (current.getMessage() != null) {
				messages.add(current.getMessage());
			}
			current = current.getCause();
		}
		return messages;
	}
}
