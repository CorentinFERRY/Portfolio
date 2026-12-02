package io.github.corentinferry.config;

import io.github.corentinferry.PortfolioBackendApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R28 of slice 9: a real startup refused because of the password hash or the
 * JWT secret never writes their value to standard output, standard error or
 * the logs, including the failure analyzer report that ApplicationContextRunner
 * does not produce.
 *
 * <p>Values are passed as command line arguments, the strictest case: a report
 * that echoed a property value would show it raw, not as an application.yml
 * placeholder.
 */
@ExtendWith(OutputCaptureExtension.class)
class AdminAuthStartupOutputTest {

	private static final String FAKE_HASH_PROBE = "LeakProbeSaltAndHash0123456789abcdefghijklmnopqrstuvw";
	private static final String SECRET_PROBE_BYTES = "leakprobe-jwt-secret-31-bytes!!";

	private static Stream<Arguments> invalidSecretValues() {
		String shortSecret = Base64.getEncoder().encodeToString(SECRET_PROBE_BYTES.getBytes());
		String nonBase64Secret = "leakprobe*jwt-secret-8c2d";
		String weakHash = "$2y$11$" + FAKE_HASH_PROBE;
		String tooCostlyHash = "$2y$15$" + FAKE_HASH_PROBE;
		String malformedHash = "leakprobe-hash-not-bcrypt-4e1b";
		return Stream.of(
				Arguments.of("portfolio.auth.jwt-secret", shortSecret,
						"portfolio.auth.jwt-secret must decode to at least 32 bytes"),
				Arguments.of("portfolio.auth.jwt-secret", nonBase64Secret,
						"portfolio.auth.jwt-secret must be base64"),
				Arguments.of("portfolio.auth.admin-password-hash", weakHash,
						"portfolio.auth.admin-password-hash must be a bcrypt hash with a cost between 12 and 14"),
				Arguments.of("portfolio.auth.admin-password-hash", tooCostlyHash,
						"portfolio.auth.admin-password-hash must be a bcrypt hash with a cost between 12 and 14"),
				Arguments.of("portfolio.auth.admin-password-hash", malformedHash,
						"portfolio.auth.admin-password-hash must be a bcrypt hash with a cost between 12 and 14"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("invalidSecretValues")
	void refusedStartupNeverWritesTheSecretValue(String property, String value, String expectedReason,
			CapturedOutput output) {
		Throwable failure = startupFailure(Map.of(property, value));

		assertNotNull(failure, "startup should have failed with an invalid " + property);
		// Proves the failure analyzer report was captured, so its absence of the value means something.
		assertTrue(output.getAll().contains(expectedReason), "failure report not captured");
		assertFalse(output.getAll().contains(value), property + " value written to the output");
		if (value.contains(FAKE_HASH_PROBE)) {
			assertFalse(output.getAll().contains(FAKE_HASH_PROBE), "hash salt written to the output");
		}
	}

	/**
	 * The Base64 decoder names the offending character of the secret ("Illegal
	 * base64 character 2a"): chained as a cause, its message would become the
	 * Reason of the failure report. Checked before the capture witness, which
	 * holds either way, so that a leak fails on this assertion.
	 */
	@Test
	void refusedStartupForANonBase64SecretNeverWritesTheDecoderMessage(CapturedOutput output) {
		Throwable failure = startupFailure(Map.of("portfolio.auth.jwt-secret", "leakprobe*jwt-secret-b64d"));

		assertNotNull(failure, "startup should have failed with a non Base64 jwt secret");
		assertFalse(output.getAll().contains("Illegal base64 character"),
				"the Base64 decoder message was written to the output");
		assertTrue(output.getAll().contains("APPLICATION FAILED TO START"), "failure report not captured");
	}

	/**
	 * Positive control: a conversion failure makes the report print the rejected
	 * value. If this test failed, the capture could not see a leak and the test
	 * above would prove nothing.
	 */
	@Test
	void captureSeesAValuePrintedByTheFailureReport(CapturedOutput output) {
		String visibleProbe = "ttlprobe-not-a-number-91c4";

		Throwable failure = startupFailure(Map.of("portfolio.auth.token-ttl-minutes", visibleProbe));

		assertNotNull(failure, "startup should have failed with a non numeric ttl");
		assertTrue(output.getAll().contains("APPLICATION FAILED TO START"), "failure report not captured");
		assertTrue(output.getAll().contains(visibleProbe), "the capture did not see the value printed by the report");
	}

	private static Throwable startupFailure(Map<String, String> overrides) {
		Map<String, String> properties = new LinkedHashMap<>();
		properties.put("server.port", "0");
		properties.put("spring.main.banner-mode", "off");
		properties.put("spring.datasource.url", "jdbc:h2:mem:admin-auth-startup-output");
		properties.put("github.token", "test-token");
		properties.put("github.owner", "testowner");
		properties.put("portfolio.auth.admin-username", "admin");
		properties.put("portfolio.auth.admin-password-hash",
				"$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0");
		properties.put("portfolio.auth.jwt-secret", Base64.getEncoder().encodeToString(new byte[32]));
		properties.putAll(overrides);
		// One argument per property: a repeated --key would be joined with a comma, not overridden.
		String[] args = properties.entrySet().stream()
				.map(entry -> "--" + entry.getKey() + "=" + entry.getValue())
				.toArray(String[]::new);
		try (ConfigurableApplicationContext context =
				new SpringApplicationBuilder(PortfolioBackendApplication.class).run(args)) {
			return null;
		} catch (RuntimeException exception) {
			return exception;
		}
	}
}
