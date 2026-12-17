package io.github.corentinferry.home;

import java.sql.SQLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Saves the initial home content at startup, in an empty database only. The
 * profile tells whether the content was already saved: once it is there,
 * nothing is read, completed nor overwritten, and a list emptied since stays
 * empty. Rows without a profile come from no known path, so the startup
 * fails instead of guessing.
 *
 * <p>Everything is saved in one transaction. It is a template, not an
 * annotation, so that a refusal at commit is caught here too: the exceptions
 * of the database quote the refused value, and Spring Boot logs the one that
 * stops a startup. Only the SQLState is kept.
 */
@Component
@ConditionalOnProperty(name = "portfolio.home.seed.enabled", havingValue = "true")
public class HomeSeeder implements ApplicationRunner {

	private static final Logger LOG = LoggerFactory.getLogger(HomeSeeder.class);

	private final HomeProfileRepository profiles;
	private final HomeBubbleRepository bubbles;
	private final HomeStepRepository steps;
	private final HomeHobbyRepository hobbies;
	private final HomeSeedReader reader;
	private final TransactionTemplate transaction;
	private final Resource file;

	public HomeSeeder(HomeProfileRepository profiles, HomeBubbleRepository bubbles, HomeStepRepository steps,
			HomeHobbyRepository hobbies, HomeSeedReader reader, TransactionTemplate transaction,
			@Value("${portfolio.home.seed.location}") Resource file) {
		this.profiles = profiles;
		this.bubbles = bubbles;
		this.steps = steps;
		this.hobbies = hobbies;
		this.reader = reader;
		this.transaction = transaction;
		this.file = file;
	}

	@Override
	public void run(ApplicationArguments arguments) {
		String outcome;
		try {
			outcome = transaction.execute(status -> fillWhenEmpty());
		}
		catch (DataAccessException | TransactionException refused) {
			throw refusal("not saved, SQLState " + sqlState(refused));
		}
		// Logged once the transaction is committed, never before.
		LOG.info("Initial home content {}", outcome);
	}

	private String fillWhenEmpty() {
		if (profiles.count() > 0) {
			return "already present, nothing inserted";
		}
		if (bubbles.count() + steps.count() + hobbies.count() > 0) {
			throw refusal("rows present without a profile");
		}
		return save(reader.read(file));
	}

	private String save(HomeContent content) {
		profiles.saveAndFlush(content.profile());
		bubbles.saveAll(content.bubbles());
		steps.saveAll(content.steps());
		hobbies.saveAll(content.hobbies());
		return "inserted: profile 1, bubbles %d, steps %d, main hobbies %d".formatted(
				content.bubbles().size(), content.steps().size(), content.hobbies().size());
	}

	private static String sqlState(Throwable refused) {
		for (Throwable current = refused; current != null; current = current.getCause()) {
			if (current instanceof SQLException sql) {
				return sql.getSQLState();
			}
		}
		return "unknown";
	}

	private static HomeSeedException refusal(String reason) {
		return new HomeSeedException("initial home content: " + reason);
	}

}
