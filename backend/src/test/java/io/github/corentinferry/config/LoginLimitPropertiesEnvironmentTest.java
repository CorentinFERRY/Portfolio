package io.github.corentinferry.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * application.yml maps the two environment variables of the limiter and
 * declares no default of its own: the defaults 3 and 15 live in
 * LoginLimitProperties only, so they cannot diverge. Model:
 * GithubLoadPropertiesStartupValidationTest.applicationYmlDeclaresLoadDefaults.
 */
class LoginLimitPropertiesEnvironmentTest {

	private static final String MAX_FAILURES = "portfolio.auth.login-limit.max-failures";
	private static final String WINDOW_MINUTES = "portfolio.auth.login-limit.window-minutes";

	// An unset variable resolves to an empty value, which the record replaces
	// with its own default: application.yml holds no second copy of it.
	@Test
	void applicationYmlLeavesTheDefaultsToTheRecord() {
		runnerWithApplicationYmlAndEnvironment(Map.of()).run(context -> {
			assertNull(context.getStartupFailure(), "context should have started");
			assertEquals("", context.getEnvironment().getProperty(MAX_FAILURES), MAX_FAILURES + " in application.yml");
			assertEquals("", context.getEnvironment().getProperty(WINDOW_MINUTES), WINDOW_MINUTES + " in application.yml");
			LoginLimitProperties bound = context.getBean(LoginLimitProperties.class);
			assertEquals(3, bound.failureLimit(), "failure limit");
			assertEquals(Duration.ofMinutes(15), bound.window(), "window");
		});
	}

	// A variable declared with no value (VAR= in a deployment file) must not
	// stop startup: it takes the same default as an unset one.
	@Test
	void emptyEnvVarPORTFOLIO_AUTH_LOGIN_MAX_FAILURESTakesTheDefault() {
		runnerWithApplicationYmlAndEnvironment(Map.of("PORTFOLIO_AUTH_LOGIN_MAX_FAILURES", "")).run(context -> {
			assertNull(context.getStartupFailure(), "context should have started");
			assertEquals("", context.getEnvironment().getProperty("PORTFOLIO_AUTH_LOGIN_MAX_FAILURES"),
					"variable present and empty");
			assertEquals(3, context.getBean(LoginLimitProperties.class).failureLimit(), "failure limit");
		});
	}

	@Test
	void emptyEnvVarPORTFOLIO_AUTH_LOGIN_WINDOW_MINUTESTakesTheDefault() {
		runnerWithApplicationYmlAndEnvironment(Map.of("PORTFOLIO_AUTH_LOGIN_WINDOW_MINUTES", "")).run(context -> {
			assertNull(context.getStartupFailure(), "context should have started");
			assertEquals("", context.getEnvironment().getProperty("PORTFOLIO_AUTH_LOGIN_WINDOW_MINUTES"),
					"variable present and empty");
			assertEquals(Duration.ofMinutes(15), context.getBean(LoginLimitProperties.class).window(), "window");
		});
	}

	@Test
	void envVarPORTFOLIO_AUTH_LOGIN_MAX_FAILURESIsBound() {
		runnerWithApplicationYmlAndEnvironment(Map.of("PORTFOLIO_AUTH_LOGIN_MAX_FAILURES", "5")).run(context -> {
			assertNull(context.getStartupFailure(), "context should have started");
			assertEquals("5", context.getEnvironment().getProperty(MAX_FAILURES), MAX_FAILURES);
			assertEquals(5, context.getBean(LoginLimitProperties.class).failureLimit(), "failure limit");
		});
	}

	@Test
	void envVarPORTFOLIO_AUTH_LOGIN_WINDOW_MINUTESIsBound() {
		runnerWithApplicationYmlAndEnvironment(Map.of("PORTFOLIO_AUTH_LOGIN_WINDOW_MINUTES", "30")).run(context -> {
			assertNull(context.getStartupFailure(), "context should have started");
			assertEquals("30", context.getEnvironment().getProperty(WINDOW_MINUTES), WINDOW_MINUTES);
			assertEquals(Duration.ofMinutes(30), context.getBean(LoginLimitProperties.class).window(), "window");
		});
	}

	/** application.yml without any profile, and an environment holding only the given variables. */
	private static ApplicationContextRunner runnerWithApplicationYmlAndEnvironment(Map<String, String> env) {
		return new ApplicationContextRunner()
				.withUserConfiguration(LoginLimitPropertiesOnly.class)
				.withInitializer(context -> {
					context.getEnvironment().getPropertySources()
							.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
					context.getEnvironment().getPropertySources()
							.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
					context.getEnvironment().getPropertySources()
							.addLast(new SystemEnvironmentPropertySource(
									StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new HashMap<>(env)));
					ConfigDataEnvironmentPostProcessor.applyTo(context.getEnvironment());
				});
	}

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(LoginLimitProperties.class)
	static class LoginLimitPropertiesOnly {
	}
}
