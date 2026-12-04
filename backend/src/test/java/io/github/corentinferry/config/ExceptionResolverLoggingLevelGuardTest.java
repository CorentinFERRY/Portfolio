package io.github.corentinferry.config;

import io.github.corentinferry.PortfolioBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggerConfiguration;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Defence in depth for R19 (ADR 0014): DefaultHandlerExceptionResolver writes
 * {@code Resolved [<exception>]} at WARN for every exception it resolves, and
 * several of those messages quote what the client sent (a method token, a
 * converted value). The global handler covers the exceptions that carry a body
 * or a rejected value; this guard covers the rest. The application started
 * with its production configuration, application.yml without the test profile
 * and without any logging property added here, must run that logger strictly
 * above WARN.
 *
 * <p>The arguments only supply what application.yml takes from the
 * environment, and an in-memory database instead of the local file
 * (model: SecurityLoggingLevelGuardTest).
 */
class ExceptionResolverLoggingLevelGuardTest {

	private static final String RESOLVER_LOGGER =
			"org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver";

	@Test
	void productionConfigurationKeepsTheExceptionResolverAboveWarn() {
		String[] args = {
				"--server.port=0",
				"--spring.main.banner-mode=off",
				"--spring.datasource.url=jdbc:h2:mem:exception-resolver-logging-level-guard",
				"--github.token=test-token",
				"--github.owner=testowner",
				"--portfolio.auth.admin-username=admin",
				"--portfolio.auth.admin-password-hash=$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0",
				"--portfolio.auth.jwt-secret=" + Base64.getEncoder().encodeToString(new byte[32])};

		try (ConfigurableApplicationContext context =
				new SpringApplicationBuilder(PortfolioBackendApplication.class).run(args)) {
			LoggerConfiguration resolver = context.getBean(LoggingSystem.class).getLoggerConfiguration(RESOLVER_LOGGER);

			assertNotNull(resolver, "no configuration for " + RESOLVER_LOGGER);
			LogLevel effective = resolver.getEffectiveLevel();
			assertNotNull(effective, "no effective level for " + RESOLVER_LOGGER);
			// LogLevel is declared from TRACE to OFF: strictly above WARN means ERROR or quieter.
			assertTrue(effective.compareTo(LogLevel.WARN) > 0,
					RESOLVER_LOGGER + " must run strictly above WARN in production, effective level: " + effective);
		}
	}
}
