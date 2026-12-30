package io.github.corentinferry.home;

import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R29 and R30 of slice 11d2: updating a main hobby is all or nothing and keeps
 * its id and its position, and moving it checks the position only.
 *
 * <p>Plain Java, without a database: a rollback cannot hide a partial change
 * here. Each test holds one assertion, on the outcome of the call followed by
 * every value of the hobby: id, title, description, position. The bounds are
 * written out, never read from the production constants.
 */
class HomeHobbyUpdateTest {

	// Both values differ from the stored ones. They are not normalized: outer
	// spaces, a decomposed accent (e, then U+0301) and a Windows line ending.
	@Test
	void replacesEveryValue() {
		HomeHobby hobby = storedHobby();

		assertEquals("accepted | [41, Th\u00e9\u00e2tre, One\nTwo, 3]",
				outcomeOf(hobby, () -> hobby.update("  The\u0301\u00e2tre ", "One\r\nTwo ")));
	}

	// The refused text has one character more than its limit. The other one is
	// valid and differs from the stored one: copied before the refusal, it would show.
	@ParameterizedTest(name = "{0}")
	@CsvSource({
			"title, hobby.title: too_long, 81, 1000",
			"description, hobby.description: too_long, 80, 1001" })
	void refusedValueChangesNothing(String value, String violation, int titleLength, int descriptionLength) {
		HomeHobby hobby = storedHobby();

		assertEquals(violation + " | [41, Reading, Mostly novels, 3]",
				outcomeOf(hobby, () -> hobby.update("T".repeat(titleLength), "D".repeat(descriptionLength))));
	}

	@Test
	void movesToThePosition() {
		HomeHobby hobby = storedHobby();

		assertEquals("accepted | [41, Reading, Mostly novels, 7]", outcomeOf(hobby, () -> hobby.moveTo(7)));
	}

	@Test
	void refusedPositionChangesNothing() {
		HomeHobby hobby = storedHobby();

		assertEquals("hobby.position: out_of_range | [41, Reading, Mostly novels, 3]",
				outcomeOf(hobby, () -> hobby.moveTo(-1)));
	}

	// The constructor refuses these titles, but the schema accepts them, so a row
	// written by hand can hold one. Hibernate sets the fields without the
	// constructor, as here. Such a hobby must still move, or it would block the
	// deletion and the ordering of all the others.
	@ParameterizedTest(name = "{0}")
	@CsvSource({
			"empty title, 0",
			"title too long, 81" })
	void movesAHobbyThatBreaksAnotherRule(String defect, int titleLength) {
		HomeHobby hobby = storedHobby();
		ReflectionTestUtils.setField(hobby, "title", "T".repeat(titleLength));

		assertEquals("accepted | [41, " + "T".repeat(titleLength) + ", Mostly novels, 7]",
				outcomeOf(hobby, () -> hobby.moveTo(7)));
	}

	/** A hobby with an id, as if it had been read from the database. */
	private static HomeHobby storedHobby() {
		HomeHobby hobby = new HomeHobby("Reading", "Mostly novels", 3);
		ReflectionTestUtils.setField(hobby, "id", 41L);
		return hobby;
	}

	/**
	 * "accepted", the message of the violation, or the whole cause chain of any
	 * other exception, then the values of the hobby after the call.
	 */
	private static String outcomeOf(HomeHobby hobby, Runnable change) {
		String outcome = "accepted";
		try {
			change.run();
		}
		catch (ContentRuleViolation violation) {
			outcome = violation.getMessage();
		}
		catch (RuntimeException other) {
			outcome = FailureChains.causeChain(other);
		}
		return outcome + " | " + Arrays.asList(hobby.id(), hobby.title(), hobby.description(), hobby.position());
	}

}
