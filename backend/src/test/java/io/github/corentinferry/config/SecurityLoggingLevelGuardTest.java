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
 * R19 of slice 9b, guarding a LIMITE of ADR 0013: at DEBUG, Spring Security
 * writes the client address (RemoteIpAddress) on requests authenticated by
 * cookie. The application started with its production configuration,
 * application.yml without the test profile and without any logging property
 * added here, must run org.springframework.security strictly above DEBUG.
 *
 * <p>The arguments only supply what application.yml takes from the
 * environment, and an in-memory database instead of the local file
 * (model: WebLoggingLevelGuardTest).
 */
class SecurityLoggingLevelGuardTest {

	private static final String SECURITY_LOGGER = "org.springframework.security";

	@Test
	void productionConfigurationKeepsSpringSecurityAboveDebug() {
		String[] args = {
				"--server.port=0",
				"--spring.main.banner-mode=off",
				"--spring.datasource.url=jdbc:h2:mem:security-logging-level-guard",
				"--github.token=test-token",
				"--github.owner=testowner",
				"--portfolio.auth.admin-username=admin",
				"--portfolio.auth.admin-password-hash=$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0",
				"--portfolio.auth.jwt-secret=" + Base64.getEncoder().encodeToString(new byte[32])};

		try (ConfigurableApplicationContext context =
				new SpringApplicationBuilder(PortfolioBackendApplication.class).run(args)) {
			LoggerConfiguration security = context.getBean(LoggingSystem.class).getLoggerConfiguration(SECURITY_LOGGER);

			assertNotNull(security, "no configuration for " + SECURITY_LOGGER);
			LogLevel effective = security.getEffectiveLevel();
			assertNotNull(effective, "no effective level for " + SECURITY_LOGGER);
			// LogLevel is declared from TRACE to OFF: strictly above DEBUG means INFO or quieter.
			assertTrue(effective.compareTo(LogLevel.DEBUG) > 0,
					SECURITY_LOGGER + " must run strictly above DEBUG in production, effective level: " + effective);
		}
	}
}
