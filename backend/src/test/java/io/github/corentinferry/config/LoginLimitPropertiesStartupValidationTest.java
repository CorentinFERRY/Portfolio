package io.github.corentinferry.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * R11 of slice 9b: the limiter bounds are checked at startup, with a fixed
 * message that never repeats the rejected value. Model:
 * GithubLoadPropertiesStartupValidationTest.
 */
class LoginLimitPropertiesStartupValidationTest {

	private static final String MAX_FAILURES = "portfolio.auth.login-limit.max-failures";
	private static final String WINDOW_MINUTES = "portfolio.auth.login-limit.window-minutes";
	private static final String MAX_FAILURES_MESSAGE = MAX_FAILURES + " must be an integer between 3 and 100";
	private static final String WINDOW_MINUTES_MESSAGE = WINDOW_MINUTES + " must be an integer between 1 and 60";
	/** Non-numeric witness, searched in every failure message. */
	private static final String NOT_A_NUMBER = "loginlimitnotanumber";

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withUserConfiguration(LoginLimitPropertiesOnly.class)
			.withInitializer(context -> {
				context.getEnvironment().getPropertySources()
						.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
				context.getEnvironment().getPropertySources()
						.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
			});

	private static Stream<Arguments> invalidProperties() {
		return Stream.of(
				Arguments.of(MAX_FAILURES + "=2", MAX_FAILURES_MESSAGE),
				Arguments.of(MAX_FAILURES + "=101", MAX_FAILURES_MESSAGE),
				Arguments.of(MAX_FAILURES + "=" + NOT_A_NUMBER, MAX_FAILURES_MESSAGE),
				// Beyond int: the parser fails like on any other non-numeric value.
				Arguments.of(MAX_FAILURES + "=2147483648", MAX_FAILURES_MESSAGE),
				Arguments.of(WINDOW_MINUTES + "=0", WINDOW_MINUTES_MESSAGE),
				Arguments.of(WINDOW_MINUTES + "=61", WINDOW_MINUTES_MESSAGE),
				Arguments.of(WINDOW_MINUTES + "=" + NOT_A_NUMBER, WINDOW_MINUTES_MESSAGE));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("invalidProperties")
	void invalidPropertyStopsStartupWithAFixedMessage(String property, String expectedMessage) {
		runner.withPropertyValues(property).run(context -> {
			Throwable failure = context.getStartupFailure();
			assertNotNull(failure, "context should have failed to start with " + property);
			Throwable rootCause = rootCauseOf(failure);
			assertEquals(IllegalStateException.class, rootCause.getClass());
			assertEquals(expectedMessage, rootCause.getMessage());
		});
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {MAX_FAILURES, WINDOW_MINUTES})
	void nonNumericValueIsRepeatedInNoFailureMessage(String property) {
		runner.withPropertyValues(property + "=" + NOT_A_NUMBER).run(context -> {
			Throwable failure = context.getStartupFailure();
			assertNotNull(failure, "context should have failed to start with a non-numeric " + property);
			List<String> messages = messagesOf(failure);
			// Without a message, the loop below would check nothing and pass.
			assertFalse(messages.isEmpty(), "no failure message to search for the rejected value");
			for (String message : messages) {
				assertFalse(message.contains(NOT_A_NUMBER), "the rejected value leaked into a failure message");
			}
		});
	}

	@Test
	void boundaryValuesBind() {
		assertStartsWith(3, Duration.ofMinutes(1), MAX_FAILURES + "=3", WINDOW_MINUTES + "=1");
		assertStartsWith(100, Duration.ofMinutes(60), MAX_FAILURES + "=100", WINDOW_MINUTES + "=60");
	}

	@Test
	void unsetValuesFallBackToThreeFailuresInFifteenMinutes() {
		assertStartsWith(3, Duration.ofMinutes(15));
	}

	private void assertStartsWith(int failureLimit, Duration window, String... properties) {
		runner.withPropertyValues(properties).run(context -> {
			assertNull(context.getStartupFailure(), "context should have started");
			LoginLimitProperties bound = context.getBean(LoginLimitProperties.class);
			assertEquals(failureLimit, bound.failureLimit(), "failure limit");
			assertEquals(window, bound.window(), "window");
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

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(LoginLimitProperties.class)
	static class LoginLimitPropertiesOnly {
	}
}
