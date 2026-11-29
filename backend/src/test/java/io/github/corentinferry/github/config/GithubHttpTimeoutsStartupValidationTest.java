package io.github.corentinferry.github.config;

import io.github.corentinferry.config.GithubPropertiesConfig;
import io.github.corentinferry.github.GithubProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A zero HTTP timeout means "wait forever" for HttpURLConnection, which would
 * defeat the bounded load wait, so it must stop startup.
 */
class GithubHttpTimeoutsStartupValidationTest {

	private static final String TOKEN_SENTINEL = "sentinel-token-9a4c07";
	private static final String CONNECT_MESSAGE = "github.connect-timeout must be positive";
	private static final String READ_MESSAGE = "github.read-timeout must be positive";

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withUserConfiguration(GithubPropertiesConfig.class)
			.withPropertyValues("github.owner=valid-owner", "github.token=" + TOKEN_SENTINEL)
			.withInitializer(context -> {
				context.getEnvironment().getPropertySources()
						.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
				context.getEnvironment().getPropertySources()
						.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
			});

	private static Stream<Arguments> nonPositiveHttpTimeouts() {
		return Stream.of(
				Arguments.of("github.connect-timeout=0", CONNECT_MESSAGE),
				Arguments.of("github.connect-timeout=-1", CONNECT_MESSAGE),
				Arguments.of("github.read-timeout=0", READ_MESSAGE),
				Arguments.of("github.read-timeout=-1", READ_MESSAGE));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("nonPositiveHttpTimeouts")
	void nonPositiveHttpTimeoutStopsStartup(String property, String expectedMessage) {
		assertStartupFailsWith(expectedMessage, property);
	}

	@Test
	void smallestPositiveHttpTimeoutsBind() {
		runner.withPropertyValues("github.connect-timeout=1", "github.read-timeout=1")
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					GithubProperties bound = context.getBean(GithubProperties.class);
					assertEquals(1, bound.getConnectTimeout());
					assertEquals(1, bound.getReadTimeout());
				});
	}

	private void assertStartupFailsWith(String expectedMessage, String property) {
		runner.withPropertyValues(property).run(context -> {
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
