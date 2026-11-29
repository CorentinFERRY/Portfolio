package io.github.corentinferry.config;

import io.github.corentinferry.PortfolioBackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggerConfiguration;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Base64;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Guards a LIMITE of ADR 0012: at DEBUG or TRACE, Spring MVC logs the parser
 * message of an unreadable body, which quotes its content (see
 * WebDebugLoggingLimitTest). The application started with its production
 * configuration, application.yml without the test profile and without any
 * logging property added here, must not run org.springframework.web at
 * those levels.
 *
 * <p>The arguments only supply what application.yml takes from the
 * environment, and an in-memory database instead of the local file.
 */
class WebLoggingLevelGuardTest {

	private static final String WEB_LOGGER = "org.springframework.web";

	@Test
	void productionConfigurationKeepsSpringMvcBelowDebug() {
		String[] args = {
				"--server.port=0",
				"--spring.main.banner-mode=off",
				"--spring.datasource.url=jdbc:h2:mem:web-logging-level-guard",
				"--github.token=test-token",
				"--github.owner=testowner",
				"--portfolio.auth.admin-username=admin",
				"--portfolio.auth.admin-password-hash=$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0",
				"--portfolio.auth.jwt-secret=" + Base64.getEncoder().encodeToString(new byte[32])};

		try (ConfigurableApplicationContext context =
				new SpringApplicationBuilder(PortfolioBackendApplication.class).run(args)) {
			LoggerConfiguration web = context.getBean(LoggingSystem.class).getLoggerConfiguration(WEB_LOGGER);

			assertNotNull(web, "no configuration for " + WEB_LOGGER);
			LogLevel effective = web.getEffectiveLevel();
			assertFalse(Set.of(LogLevel.DEBUG, LogLevel.TRACE).contains(effective),
					WEB_LOGGER + " must not run at DEBUG or TRACE in production, effective level: " + effective);
		}
	}
}
