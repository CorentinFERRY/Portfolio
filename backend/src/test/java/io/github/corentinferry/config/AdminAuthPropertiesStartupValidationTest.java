package io.github.corentinferry.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * R1 and R2 of slice 9: the admin credentials and the JWT secret are checked
 * when the application starts, and no failure message repeats a value.
 */
class AdminAuthPropertiesStartupValidationTest {

	// 53 characters of the bcrypt alphabet: a well-formed but fake salt and hash.
	private static final String FAKE_SALT_AND_HASH = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0";
	private static final String VALID_USERNAME = "admin";
	private static final String VALID_HASH = bcryptHash("$2y$", "12");
	private static final String VALID_SECRET = base64OfLength(32);

	private static final String USERNAME_REQUIRED = "portfolio.auth.admin-username is required";
	private static final String USERNAME_INVALID = "portfolio.auth.admin-username is invalid";
	private static final String HASH_REQUIRED = "portfolio.auth.admin-password-hash is required";
	private static final String HASH_INVALID =
			"portfolio.auth.admin-password-hash must be a bcrypt hash with a cost between 12 and 14";
	private static final String SECRET_REQUIRED = "portfolio.auth.jwt-secret is required";
	private static final String SECRET_NOT_BASE64 = "portfolio.auth.jwt-secret must be base64";
	private static final String SECRET_TOO_SHORT = "portfolio.auth.jwt-secret must decode to at least 32 bytes";
	private static final String TTL_OUT_OF_RANGE = "portfolio.auth.token-ttl-minutes must be between 5 and 120";

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(AdminAuthProperties.class)
	static class PropertiesOnly {
	}

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withUserConfiguration(PropertiesOnly.class)
			.withInitializer(context -> {
				context.getEnvironment().getPropertySources()
						.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
				context.getEnvironment().getPropertySources()
						.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
			});

	private static Stream<Arguments> invalidProperties() {
		return Stream.of(
				Arguments.of("portfolio.auth.admin-username=", USERNAME_REQUIRED),
				Arguments.of("portfolio.auth.admin-username=   ", USERNAME_REQUIRED),
				Arguments.of("portfolio.auth.admin-username=ad min", USERNAME_INVALID),
				Arguments.of("portfolio.auth.admin-username=admin@site", USERNAME_INVALID),
				Arguments.of("portfolio.auth.admin-username=adminé", USERNAME_INVALID),
				Arguments.of("portfolio.auth.admin-username=" + "a".repeat(65), USERNAME_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=", HASH_REQUIRED),
				Arguments.of("portfolio.auth.admin-password-hash=not-a-hash", HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2y$", "11"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2a$", "11"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2y$", "15"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2b$", "15"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2y$", "31"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2y$", "04"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2y$", "32"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2x$", "12"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + bcryptHash("$2$", "12"), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + VALID_HASH.substring(1), HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + VALID_HASH + "a", HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + VALID_HASH.substring(0, VALID_HASH.length() - 1),
						HASH_INVALID),
				Arguments.of("portfolio.auth.admin-password-hash=" + VALID_HASH.replace('a', '+'), HASH_INVALID),
				Arguments.of("portfolio.auth.jwt-secret=", SECRET_REQUIRED),
				Arguments.of("portfolio.auth.jwt-secret=   ", SECRET_REQUIRED),
				Arguments.of("portfolio.auth.jwt-secret=not*base64!", SECRET_NOT_BASE64),
				Arguments.of("portfolio.auth.jwt-secret=" + VALID_SECRET.replace('A', '-'), SECRET_NOT_BASE64),
				Arguments.of("portfolio.auth.jwt-secret=" + base64OfLength(31), SECRET_TOO_SHORT),
				Arguments.of("portfolio.auth.jwt-secret=" + base64OfLength(1), SECRET_TOO_SHORT),
				Arguments.of("portfolio.auth.token-ttl-minutes=4", TTL_OUT_OF_RANGE),
				Arguments.of("portfolio.auth.token-ttl-minutes=0", TTL_OUT_OF_RANGE),
				Arguments.of("portfolio.auth.token-ttl-minutes=-30", TTL_OUT_OF_RANGE),
				Arguments.of("portfolio.auth.token-ttl-minutes=121", TTL_OUT_OF_RANGE));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("invalidProperties")
	void invalidPropertyStopsStartup(String property, String expectedMessage) {
		runner.withPropertyValues(validProperties())
				.withPropertyValues(property)
				.run(context -> assertRootCause(context.getStartupFailure(), expectedMessage, property));
	}

	@Test
	void missingPropertiesStopStartup() {
		runner.run(context -> assertRootCause(context.getStartupFailure(), USERNAME_REQUIRED, "no property"));
	}

	private static Stream<Arguments> secretValuesThatMustNotLeak() {
		String shortSecret = base64OfLength(31);
		String weakHash = bcryptHash("$2y$", "11");
		String nonBase64Secret = "leak-probe*secret-7f3a91";
		return Stream.of(
				Arguments.of("portfolio.auth.jwt-secret=" + shortSecret, shortSecret),
				Arguments.of("portfolio.auth.jwt-secret=" + nonBase64Secret, nonBase64Secret),
				Arguments.of("portfolio.auth.admin-password-hash=" + weakHash, weakHash),
				Arguments.of("portfolio.auth.admin-password-hash=" + weakHash, FAKE_SALT_AND_HASH));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("secretValuesThatMustNotLeak")
	void failureMessagesNeverRepeatTheSecretValue(String property, String forbiddenText) {
		runner.withPropertyValues(validProperties())
				.withPropertyValues(property)
				.run(context -> {
					Throwable failure = context.getStartupFailure();
					assertNotNull(failure, "context should have failed to start with " + property);
					for (String message : messagesOf(failure)) {
						// Names the leaking property only: the message would carry the value.
						assertFalse(message.contains(forbiddenText), "a secret value of "
								+ property.substring(0, property.indexOf('=')) + " leaked into a failure message");
					}
				});
	}

	@Test
	void toStringNeverShowsTheHashOrTheSecret() {
		runner.withPropertyValues(validProperties())
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					String text = context.getBean(AdminAuthProperties.class).toString();
					assertFalse(text.contains(VALID_SECRET), "jwt secret shown by toString: " + text);
					assertFalse(text.contains(FAKE_SALT_AND_HASH), "password hash shown by toString: " + text);
				});
	}

	private static Stream<Arguments> acceptedHashes() {
		// $2y$ is what htpasswd, the documented tool, produces.
		return Stream.of(
				Arguments.of("$2y$", "12"), Arguments.of("$2y$", "13"), Arguments.of("$2y$", "14"),
				Arguments.of("$2a$", "12"), Arguments.of("$2a$", "14"),
				Arguments.of("$2b$", "12"), Arguments.of("$2b$", "14"));
	}

	@ParameterizedTest(name = "{0}{1}$")
	@MethodSource("acceptedHashes")
	void acceptedHashBinds(String versionPrefix, String cost) {
		String hash = bcryptHash(versionPrefix, cost);
		runner.withPropertyValues(validProperties())
				.withPropertyValues("portfolio.auth.admin-password-hash=" + hash)
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					assertEquals(hash, context.getBean(AdminAuthProperties.class).adminPasswordHash());
				});
	}

	@Test
	void boundaryValuesBind() {
		String longestUsername = "aZ0._-" + "b".repeat(58);
		runner.withPropertyValues(validProperties())
				.withPropertyValues(
						"portfolio.auth.admin-username=" + longestUsername,
						"portfolio.auth.jwt-secret=" + VALID_SECRET,
						"portfolio.auth.token-ttl-minutes=5")
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					AdminAuthProperties bound = context.getBean(AdminAuthProperties.class);
					assertEquals(longestUsername, bound.adminUsername());
					assertEquals(5, bound.tokenTtlMinutes());
				});
		runner.withPropertyValues(validProperties())
				.withPropertyValues(
						"portfolio.auth.admin-username=a",
						"portfolio.auth.token-ttl-minutes=120")
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					AdminAuthProperties bound = context.getBean(AdminAuthProperties.class);
					assertEquals("a", bound.adminUsername());
					assertEquals(120, bound.tokenTtlMinutes());
				});
	}

	@Test
	void longerSecretIsAccepted() {
		runner.withPropertyValues(validProperties())
				.withPropertyValues("portfolio.auth.jwt-secret=" + base64OfLength(64))
				.run(context -> assertNull(context.getStartupFailure(), "context should have started"));
	}

	@Test
	void unsetTokenTtlFallsBackToThirtyMinutes() {
		runner.withPropertyValues(validProperties())
				.run(context -> {
					assertNull(context.getStartupFailure(), "context should have started");
					assertEquals(30, context.getBean(AdminAuthProperties.class).tokenTtlMinutes());
				});
	}

	@Test
	void environmentVariablesBindThroughApplicationYml() {
		Map<String, String> env = Map.of(
				"PORTFOLIO_ADMIN_USERNAME", "env-admin",
				"PORTFOLIO_ADMIN_PASSWORD_HASH", VALID_HASH,
				"PORTFOLIO_AUTH_JWT_SECRET", VALID_SECRET,
				"PORTFOLIO_AUTH_TOKEN_TTL_MINUTES", "45");
		envRunnerWithSystemEnvironment(env).run(context -> {
			assertNull(context.getStartupFailure(), "context should have started");
			AdminAuthProperties bound = context.getBean(AdminAuthProperties.class);
			assertEquals("env-admin", bound.adminUsername());
			assertEquals(VALID_HASH, bound.adminPasswordHash());
			assertEquals(45, bound.tokenTtlMinutes());
		});
	}

	@Test
	void applicationYmlLeavesCredentialsEmptyAndDefaultsTheTtl() {
		ApplicationContextRunner ymlRunner = new ApplicationContextRunner()
				.withInitializer(context -> {
					context.getEnvironment().getPropertySources()
							.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
					ConfigDataEnvironmentPostProcessor.applyTo(context.getEnvironment());
				});
		ymlRunner.run(context -> {
			assertEquals("", context.getEnvironment().getProperty("portfolio.auth.admin-username"));
			assertEquals("", context.getEnvironment().getProperty("portfolio.auth.admin-password-hash"));
			assertEquals("", context.getEnvironment().getProperty("portfolio.auth.jwt-secret"));
			assertEquals("30", context.getEnvironment().getProperty("portfolio.auth.token-ttl-minutes"));
		});
	}

	private ApplicationContextRunner envRunnerWithSystemEnvironment(Map<String, String> env) {
		return new ApplicationContextRunner()
				.withUserConfiguration(PropertiesOnly.class)
				.withInitializer(context -> {
					ConfigDataEnvironmentPostProcessor.applyTo(context.getEnvironment());
					context.getEnvironment().getPropertySources()
							.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
					context.getEnvironment().getPropertySources()
							.addLast(new SystemEnvironmentPropertySource("systemEnvironment", new HashMap<>(env)));
				});
	}

	private static String[] validProperties() {
		return new String[] {
				"portfolio.auth.admin-username=" + VALID_USERNAME,
				"portfolio.auth.admin-password-hash=" + VALID_HASH,
				"portfolio.auth.jwt-secret=" + VALID_SECRET};
	}

	private static String bcryptHash(String versionPrefix, String cost) {
		return versionPrefix + cost + "$" + FAKE_SALT_AND_HASH;
	}

	private static String base64OfLength(int byteCount) {
		byte[] bytes = new byte[byteCount];
		for (int i = 0; i < byteCount; i++) {
			bytes[i] = (byte) (i * 7 + 1);
		}
		return Base64.getEncoder().encodeToString(bytes);
	}

	private static void assertRootCause(Throwable failure, String expectedMessage, String property) {
		assertNotNull(failure, "context should have failed to start with " + property);
		Throwable rootCause = failure;
		while (rootCause.getCause() != null) {
			rootCause = rootCause.getCause();
		}
		assertEquals(IllegalStateException.class, rootCause.getClass());
		assertEquals(expectedMessage, rootCause.getMessage());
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
