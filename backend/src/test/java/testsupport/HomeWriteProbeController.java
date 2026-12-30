package testsupport;

import io.github.corentinferry.controller.HomeContentWrites;
import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.BubbleGroup;
import io.github.corentinferry.home.HomeBubble;
import io.github.corentinferry.home.HomeBubbleRepository;
import io.github.corentinferry.home.HomeHobby;
import io.github.corentinferry.home.HomeProfile;
import io.github.corentinferry.home.ProfileStatus;
import jakarta.persistence.EntityManager;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stands in for the admin controllers that will write the home content, so
 * that the handling of their write errors is proven before any of them
 * exists. Outside io.github.corentinferry on purpose: only the tests that
 * import it see it.
 *
 * <p>Each refusal is a real one: a content rule, a constraint of the schema, a
 * value too long for its column, a table that does not exist. The refused
 * value holds the fixed witness, in mixed case. Before the exception goes on
 * to the handler, the probe records whether its cause chain quotes the
 * witness, so that a test can prove that there was something to leak (lesson
 * 9 of slice 11b). Each SQL text is one literal, values bound as parameters.
 */
@HomeContentWrites
@RestController
public class HomeWriteProbeController {

	public static final String PATH = "/api/admin/home-write-probe/";
	public static final String MARKER = "Rq11dWrite";
	public static final String FRAGMENT = "Z7pQ3";
	/**
	 * Letters and digits only, so that it is also a valid SQL identifier. The
	 * two queries on a missing table write it out in full, in one literal.
	 */
	public static final String WITNESS = MARKER + FRAGMENT + "k";

	private final HomeBubbleRepository bubbles;
	private final EntityManager entityManager;
	private final TransactionTemplate transactionTemplate;
	private final JdbcTemplate jdbcTemplate;
	private final AtomicReference<Boolean> lastChainHoldsWitness = new AtomicReference<>();

	public HomeWriteProbeController(HomeBubbleRepository bubbles, EntityManager entityManager,
			TransactionTemplate transactionTemplate, JdbcTemplate jdbcTemplate) {
		this.bubbles = bubbles;
		this.entityManager = entityManager;
		this.transactionTemplate = transactionTemplate;
		this.jdbcTemplate = jdbcTemplate;
	}

	/** 204 when nothing is refused, which no refusal below allows. */
	@PostMapping(PATH + "{refusal}")
	public ResponseEntity<Void> refuse(@PathVariable String refusal) {
		lastChainHoldsWitness.set(null);
		try {
			run(refusal);
		}
		catch (RuntimeException refused) {
			lastChainHoldsWitness.set(holdsWitness(refused));
			throw refused;
		}
		return ResponseEntity.noContent().build();
	}

	/** Whether the cause chain of the last refusal quoted the witness; null when nothing was refused. */
	public Boolean lastChainHoldsWitness() {
		return lastChainHoldsWitness.get();
	}

	private void run(String refusal) {
		switch (refusal) {
			case "label-too-long" -> new HomeBubble(BubbleGroup.TOOL, WITNESS.repeat(3), 0);
			case "title-line-break" -> new HomeHobby(WITNESS + "\n" + WITNESS, "Description", 0);
			case "illegal-argument" -> throw new IllegalArgumentException("probe refusal without any value");
			case "duplicate-bubble" -> {
				bubbles.save(witnessBubble());
				bubbles.save(witnessBubble());
			}
			case "duplicate-bubble-entity-manager" -> {
				bubbles.save(witnessBubble());
				transactionTemplate.executeWithoutResult(status -> entityManager.persist(witnessBubble()));
			}
			case "second-profile" -> {
				transactionTemplate.executeWithoutResult(status -> entityManager.persist(witnessProfile()));
				transactionTemplate.executeWithoutResult(status -> entityManager.persist(witnessProfile()));
			}
			case "value-too-long" -> jdbcTemplate.update(
					"INSERT INTO home_hobby (title, description, position) VALUES (?, ?, 0)", WITNESS.repeat(20),
					"Description");
			case "bad-grammar" -> jdbcTemplate.queryForList("SELECT 1 FROM missing_Rq11dWriteZ7pQ3k");
			case "persistence-bad-grammar" ->
				entityManager.createNativeQuery("SELECT 1 FROM missing_Rq11dWriteZ7pQ3k").getResultList();
			case "empty-result" ->
				jdbcTemplate.queryForObject("SELECT position FROM home_hobby WHERE id = -1", Integer.class);
			default -> throw new IllegalStateException("unknown probe refusal");
		}
	}

	private static HomeBubble witnessBubble() {
		return new HomeBubble(BubbleGroup.TOOL, WITNESS + " label", 0);
	}

	private static HomeProfile witnessProfile() {
		return new HomeProfile("Probe name", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_NOW, null,
				WITNESS + " place", "Title", "Presentation", "contact@example.com", null, null, null, null);
	}

	private static boolean holdsWitness(Throwable refused) {
		for (Throwable current = refused; current != null; current = current.getCause()) {
			String message = String.valueOf(current.getMessage()).toLowerCase(Locale.ROOT);
			if (message.contains(MARKER.toLowerCase(Locale.ROOT)) || message.contains(FRAGMENT.toLowerCase(Locale.ROOT))) {
				return true;
			}
		}
		return false;
	}

}
