package io.github.corentinferry.home;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import io.github.corentinferry.config.ProductionContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R30 (Q11 of slice 11b): a row refused by the database never puts the stored
 * content in the output. H2 quotes the whole existing row, e-mail included,
 * in the message of a primary key violation, and Hibernate logs that message.
 * The application runs with its production configuration, so the logging is
 * the one of application.yml, and the output is the real one.
 *
 * <p>The witness is fixed and starts with a marker; it is searched whole, by
 * marker and by a fragment, ignoring case. Failure messages mask it. The
 * exception itself keeps the value: whoever handles it must not log it.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeProfileRefusalLoggingTest {

	private static final String MARKER = "rq11brefusal";
	private static final String FRAGMENT = "H6sD2";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "v@example.com";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		context = ProductionContext.start("home-profile-refusal-logging");
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@Test
	void refusedSecondProfileIsNotLogged(CapturedOutput output) {
		insertProfile();
		assertEquals("23505, witness in the message: true", refusalOfASecondProfile());

		List<String> leaking = output.getAll().lines().filter(line -> SECRETS.matcher(line).find())
				.map(HomeProfileRefusalLoggingTest::masked).toList();
		assertTrue(leaking.isEmpty(), () -> "the output holds a part of the witness: " + leaking);
	}

	// Without it, a silent console would make the test above green for nothing.
	@Test
	void productionWarningsReachTheCapturedOutput(CapturedOutput output) {
		LoggerFactory.getLogger(HomeProfileRefusalLoggingTest.class).warn("capture control line");

		assertTrue(output.getAll().contains("capture control line"), "a WARN line must reach the captured output");
	}

	/**
	 * The SQLState of the refusal, and whether the database message quotes the
	 * witness: if it did not, there would be nothing to leak.
	 */
	private static String refusalOfASecondProfile() {
		try {
			insertProfile();
		}
		catch (PersistenceException refused) {
			for (Throwable current = refused; current != null; current = current.getCause()) {
				if (current instanceof SQLException sql) {
					return sql.getSQLState() + ", witness in the message: "
							+ String.valueOf(sql.getMessage()).toLowerCase(Locale.ROOT)
									.contains(WITNESS.toLowerCase(Locale.ROOT));
				}
			}
			return "no SQLException in " + masked(FailureChains.causeChain(refused));
		}
		return "nothing thrown";
	}

	/** persist, not the repository: save would merge a profile whose id is set, and update the row. */
	private static void insertProfile() {
		try (EntityManager entityManager = context.getBean(EntityManagerFactory.class).createEntityManager()) {
			entityManager.getTransaction().begin();
			try {
				entityManager.persist(ProfileFields.valid().with(fields -> fields.email = WITNESS).build());
				entityManager.flush();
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
