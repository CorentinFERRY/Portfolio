package io.github.corentinferry.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R29 (Q11 of slice 11b): Hibernate 7.4.5 writes the message of every
 * SQLException at WARN (SqlExceptionHelper.logExceptions, category
 * org.hibernate.orm.jdbc.error, read in the jar), and H2 quotes the stored
 * values in the message of a refused row. Nothing in that method is written
 * at ERROR. HomeProfileRefusalLoggingTest proves the effect on the output;
 * this guard names the setting it depends on.
 */
class HibernateErrorLoggingLevelGuardTest {

	private static final String ERROR_LOGGER = "org.hibernate.orm.jdbc.error";

	@Test
	void productionKeepsTheSqlErrorLoggerAboveWarn() {
		try (ConfigurableApplicationContext context = ProductionContext.start("hibernate-error-logging-level-guard")) {
			// getLogger creates the logger when it is missing, so the level inherited
			// from the root is read, never null.
			Level effective = ((Logger) LoggerFactory.getLogger(ERROR_LOGGER)).getEffectiveLevel();

			assertTrue(effective.isGreaterOrEqual(Level.ERROR),
					() -> ERROR_LOGGER + " must run strictly above WARN in production, effective level: " + effective);
		}
	}

}
