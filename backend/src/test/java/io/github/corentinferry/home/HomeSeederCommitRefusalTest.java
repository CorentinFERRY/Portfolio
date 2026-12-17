package io.github.corentinferry.home;

import java.sql.SQLException;
import java.util.List;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/**
 * R115 to R117 when every row is accepted and the commit itself is refused.
 * The schema has no constraint checked at commit, so no real startup gets
 * there: a fake transaction manager refuses instead, and the repositories are
 * mocks that see an empty database.
 */
class HomeSeederCommitRefusalTest {

	private static final TransactionSystemException WITH_SQL_STATE =
			new TransactionSystemException("fake commit refusal", new SQLException("fake database message", "40001"));
	private static final TransactionSystemException WITHOUT_SQL_STATE =
			new TransactionSystemException("fake commit refusal");

	@Test
	void keepsOnlyTheSqlState() {
		RuntimeException thrown = thrownWhenCommitGives(WITH_SQL_STATE);

		assertEquals("io.github.corentinferry.home.HomeSeedException: initial home content: not saved, SQLState 40001",
				String.valueOf(thrown));
	}

	@Test
	void saysUnknownWithoutAnSqlException() {
		RuntimeException thrown = thrownWhenCommitGives(WITHOUT_SQL_STATE);

		assertEquals("io.github.corentinferry.home.HomeSeedException: initial home content: not saved, SQLState unknown",
				String.valueOf(thrown));
	}

	/** The thrown class comes with the cause, so that a commit that is not refused never passes. */
	@Test
	void chainsNoCause() {
		RuntimeException thrown = thrownWhenCommitGives(WITH_SQL_STATE);

		assertEquals("HomeSeedException, cause null", thrown == null ? "nothing thrown"
				: thrown.getClass().getSimpleName() + ", cause " + thrown.getCause());
	}

	/** The accepted commit proves that the line is seen when it is written. */
	@Test
	void logsTheInsertionOnlyOnceCommitted() {
		assertEquals(List.of("accepted: 1 line", "refused: 0 line"), List.of(
				"accepted: " + insertedLinesWhenCommitGives(null) + " line",
				"refused: " + insertedLinesWhenCommitGives(WITH_SQL_STATE) + " line"));
	}

	private static long insertedLinesWhenCommitGives(TransactionSystemException refusal) {
		Logger logger = (Logger) LoggerFactory.getLogger(HomeSeeder.class);
		Level previousLevel = logger.getLevel();
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		logger.setLevel(Level.INFO);
		logger.addAppender(appender);
		try {
			thrownWhenCommitGives(refusal);
			return appender.list.stream()
					.filter(event -> event.getFormattedMessage().startsWith("Initial home content inserted")).count();
		}
		finally {
			logger.detachAppender(appender);
			logger.setLevel(previousLevel);
			appender.stop();
		}
	}

	/** What the seeder throws, or null; a null refusal accepts the commit. */
	private static RuntimeException thrownWhenCommitGives(TransactionSystemException refusal) {
		HomeSeeder seeder = new HomeSeeder(mock(HomeProfileRepository.class), mock(HomeBubbleRepository.class),
				mock(HomeStepRepository.class), mock(HomeHobbyRepository.class), new HomeSeedReader(),
				new TransactionTemplate(new FakeTransactionManager(refusal)),
				new ClassPathResource("home/test-content.json"));
		try {
			seeder.run(null);
			return null;
		}
		catch (RuntimeException thrown) {
			return thrown;
		}
	}

	private record FakeTransactionManager(TransactionSystemException refusal) implements PlatformTransactionManager {

		@Override
		public TransactionStatus getTransaction(TransactionDefinition definition) {
			return new SimpleTransactionStatus();
		}

		@Override
		public void commit(TransactionStatus status) {
			if (refusal != null) {
				throw refusal;
			}
		}

		@Override
		public void rollback(TransactionStatus status) {
			// Nothing to undo: the repositories are mocks.
		}

	}

}
