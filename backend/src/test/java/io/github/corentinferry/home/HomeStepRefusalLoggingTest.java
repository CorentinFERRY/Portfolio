package io.github.corentinferry.home;

import java.sql.SQLException;
import java.util.List;
import java.util.regex.Pattern;

import io.github.corentinferry.config.ProductionContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R82 (Q11 of slice 11b): a step refused by the database never reaches the
 * output. The Java rules refuse a long title first, so a native query sends
 * one to the column: H2 quotes it in the message of the refusal, which it
 * does not for a CHECK, and Hibernate logs that message at WARN. The
 * application runs with its production configuration;
 * HomeProfileRefusalLoggingTest proves that a WARN line reaches the captured
 * output.
 *
 * <p>The witness is fixed; it is searched whole, by marker and by a fragment,
 * ignoring case. It starts the title, since H2 only quotes the first 80
 * characters. Failure messages mask it.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeStepRefusalLoggingTest {

	private static final String MARKER = "rq11bstep";
	private static final String FRAGMENT = "T5mL8";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "z";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		context = ProductionContext.start("home-step-refusal-logging");
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@Test
	void refusedStepIsNotLogged(CapturedOutput output) {
		assertEquals("22001, witness in the message: true", refusalOfALongTitle());

		List<String> leaking = output.getAll().lines().filter(line -> SECRETS.matcher(line).find())
				.map(HomeStepRefusalLoggingTest::masked).toList();
		assertTrue(leaking.isEmpty(), () -> "the output holds a part of the witness: " + leaking);
	}

	/**
	 * The SQLState of the refusal, and whether the database message quotes the
	 * witness: if it did not, there would be nothing to leak.
	 */
	private static String refusalOfALongTitle() {
		try {
			insertStep(WITNESS + "a".repeat(240));
		}
		catch (RuntimeException refused) {
			for (Throwable current = refused; current != null; current = current.getCause()) {
				if (current instanceof SQLException sql) {
					return sql.getSQLState() + ", witness in the message: "
							+ SECRETS.matcher(String.valueOf(sql.getMessage())).find();
				}
			}
			return "no SQLException in " + masked(FailureChains.causeChain(refused));
		}
		return "nothing thrown";
	}

	private static void insertStep(String title) {
		try (EntityManager entityManager = context.getBean(EntityManagerFactory.class).createEntityManager()) {
			entityManager.getTransaction().begin();
			try {
				entityManager.createNativeQuery(
						"INSERT INTO home_step (step_type, title, start_year, position) VALUES (?1, ?2, ?3, ?4)")
						.setParameter(1, "EDUCATION")
						.setParameter(2, title)
						.setParameter(3, 2018)
						.setParameter(4, 1)
						.executeUpdate();
				entityManager.getTransaction().commit();
			}
			finally {
				if (entityManager.getTransaction().isActive()) {
					entityManager.getTransaction().rollback();
				}
			}
		}
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
