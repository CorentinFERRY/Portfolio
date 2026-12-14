package io.github.corentinferry.config;

import io.github.corentinferry.PortfolioBackendApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggerConfiguration;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R27 (Q11 of slice 11b): at TRACE, Hibernate 7.4.5 writes every bound
 * parameter ({@code binding parameter (%s:%s) <- [%s]}, category
 * org.hibernate.orm.jdbc.bind, JdbcBindingLogging) and every value read
 * ({@code extracted value (%s:%s) -> [%s]}, category
 * org.hibernate.orm.jdbc.extract, JdbcExtractingLogging), both read in the
 * jar. The home content, e-mail included, must never reach the logs. The
 * application started with its production configuration, application.yml
 * without the test profile and without any logging property added here, must
 * run both loggers strictly above TRACE.
 *
 * <p>The arguments only supply what application.yml takes from the
 * environment, and an in-memory database instead of the local file
 * (model: ExceptionResolverLoggingLevelGuardTest). The context is started
 * once for both loggers.
 */
class HibernateValueLoggingLevelGuardTest {

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		String[] args = {
				"--server.port=0",
				"--spring.main.banner-mode=off",
				"--spring.datasource.url=jdbc:h2:mem:hibernate-value-logging-level-guard",
				"--github.token=test-token",
				"--github.owner=testowner",
				"--portfolio.auth.admin-username=admin",
				"--portfolio.auth.admin-password-hash=$2y$12$abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0",
				"--portfolio.auth.jwt-secret=" + Base64.getEncoder().encodeToString(new byte[32])};
		context = new SpringApplicationBuilder(PortfolioBackendApplication.class).run(args);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "org.hibernate.orm.jdbc.bind", "org.hibernate.orm.jdbc.extract" })
	void productionKeepsValueLoggersAboveTrace(String logger) {
		LoggerConfiguration configuration = context.getBean(LoggingSystem.class).getLoggerConfiguration(logger);
		LogLevel effective = configuration == null ? null : configuration.getEffectiveLevel();

		// LogLevel is declared from TRACE to OFF: strictly above TRACE means DEBUG or quieter.
		assertTrue(effective != null && effective.compareTo(LogLevel.TRACE) > 0,
				() -> logger + " must run strictly above TRACE in production, effective level: " + effective);
	}

}
