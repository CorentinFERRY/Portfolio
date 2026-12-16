package io.github.corentinferry.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.context.ConfigurableApplicationContext;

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
 * <p>This guard checks the effective level, inherited levels included. MH357
 * (both settings removed, INFO inherited) is therefore a wanted survivor, not
 * a gap: the bind and extract settings stay in application.yml as a statement
 * of intent, but the safety rests on the effective level.
 *
 * <p>The context is the one of {@link ProductionContext}, started once for
 * both loggers.
 */
class HibernateValueLoggingLevelGuardTest {

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		context = ProductionContext.start("hibernate-value-logging-level-guard");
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
		// getLogger creates the logger when it is missing, so the level inherited
		// from its parents is read, never null.
		Level effective = ((Logger) LoggerFactory.getLogger(logger)).getEffectiveLevel();

		assertTrue(effective.isGreaterOrEqual(Level.DEBUG),
				() -> logger + " must run strictly above TRACE in production, effective level: " + effective);
	}

}
