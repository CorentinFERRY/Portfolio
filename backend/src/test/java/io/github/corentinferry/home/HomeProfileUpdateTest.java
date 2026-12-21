package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R50 of slice 11d: the update of the profile is all or nothing. The new
 * values go through the rules of the constructor, and a refused value leaves
 * every value as it was, the ones validated before it included.
 *
 * <p>Plain Java, without a database: a rollback cannot hide a partial update
 * here. The stored values come from {@link ProfileFields#valid()}; the new
 * ones differ from them and from each other, so that a value put in the wrong
 * place is seen. Each expected list is written out in full.
 */
class HomeProfileUpdateTest {

	/** The values of {@link ProfileFields#valid()}, id first, in the order of the getters. */
	private static final List<Object> STORED = Arrays.asList(1, "Someone Example", ProfileStatus.SEEKING_JOB,
			Availability.AVAILABLE_LATER, "From September", "Nantes", "Backend developer", "First line\nSecond line",
			"someone@example.com", "https://www.linkedin.com/in/someone", "https://github.com/someone", "/cv.pdf",
			"Two weeks at school, two weeks at work");

	@Test
	void updatesEveryValue() {
		HomeProfile profile = ProfileFields.valid().build();

		accepted(() -> profile.update("Other Person", ProfileStatus.EMPLOYED, Availability.UNAVAILABLE,
				"Not before March", "Lyon", "Java engineer", "Third line\nFourth line", "other@example.org",
				"https://www.linkedin.com/in/other-person", "https://github.com/other-person", "/resume.pdf",
				"Full time"));

		assertEquals(Arrays.asList(1, "Other Person", ProfileStatus.EMPLOYED, Availability.UNAVAILABLE,
				"Not before March", "Lyon", "Java engineer", "Third line\nFourth line", "other@example.org",
				"https://www.linkedin.com/in/other-person", "https://github.com/other-person", "/resume.pdf",
				"Full time"), valuesOf(profile));
	}

	@Test
	void clearsEveryOptional() {
		HomeProfile profile = ProfileFields.valid().build();

		accepted(() -> profile.update("Other Person", ProfileStatus.EMPLOYED, Availability.UNAVAILABLE, null, "Lyon",
				"Java engineer", "Third line\nFourth line", "other@example.org", null, null, null, null));

		assertEquals(Arrays.asList(1, "Other Person", ProfileStatus.EMPLOYED, Availability.UNAVAILABLE, null, "Lyon",
				"Java engineer", "Third line\nFourth line", "other@example.org", null, null, null, null),
				valuesOf(profile));
	}

	// The work rhythm is the last value the constructor checks: every other new
	// value has passed its rule when it is refused.
	@Test
	void lastValidatedFieldInvalidChangesNothing() {
		HomeProfile profile = ProfileFields.valid().build();

		assertEquals("profile.workRhythm: too_long | " + STORED,
				refusal(profile, () -> profile.update("Other Person", ProfileStatus.EMPLOYED, Availability.UNAVAILABLE,
						"Not before March", "Lyon", "Java engineer", "Third line\nFourth line", "other@example.org",
						"https://www.linkedin.com/in/other-person", "https://github.com/other-person", "/resume.pdf",
						"w".repeat(201))));
	}

	// The full name is the first value the constructor checks.
	@Test
	void firstValidatedFieldInvalidChangesNothing() {
		HomeProfile profile = ProfileFields.valid().build();

		assertEquals("profile.fullName: missing | " + STORED,
				refusal(profile, () -> profile.update(null, ProfileStatus.EMPLOYED, Availability.UNAVAILABLE,
						"Not before March", "Lyon", "Java engineer", "Third line\nFourth line", "other@example.org",
						"https://www.linkedin.com/in/other-person", "https://github.com/other-person", "/resume.pdf",
						"Full time")));
	}

	private static List<Object> valuesOf(HomeProfile profile) {
		return Arrays.asList(profile.id(), profile.fullName(), profile.status(), profile.availability(),
				profile.availabilityNote(), profile.location(), profile.title(), profile.presentation(), profile.email(),
				profile.linkedin(), profile.githubUrl(), profile.cvLink(), profile.workRhythm());
	}

	private static void accepted(Runnable update) {
		try {
			update.run();
		}
		catch (RuntimeException refused) {
			fail("expected the update to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	/** The message of the violation, or "nothing thrown", then the values of the profile after the call. */
	private static String refusal(HomeProfile profile, Runnable update) {
		String thrown = "nothing thrown";
		try {
			update.run();
		}
		catch (ContentRuleViolation violation) {
			thrown = violation.getMessage();
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + FailureChains.causeChain(other));
		}
		return thrown + " | " + valuesOf(profile);
	}

}
