package io.github.corentinferry.home;

import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R2 and R3 of slice 11d2: updating a step is all or nothing and keeps its id
 * and its position, and moving it checks the position only.
 *
 * <p>Plain Java, without a database: a rollback cannot hide a partial change
 * here. Each test holds one assertion, on the outcome of the call followed by
 * every value of the step: id, type, title, place, detail, start year, start
 * month, end year, end month, position. The expected texts are written out in
 * full.
 */
class HomeStepUpdateTest {

	// Every value differs from the stored one. The texts are not normalized: outer
	// spaces, a decomposed accent (e, then U+0301) and a Windows line ending.
	@Test
	void replacesEveryValue() {
		HomeStep step = storedStep();

		assertEquals("accepted | [41, EXPERIENCE, D\u00e9veloppeur, Rennes, One\nTwo, 2021, 2, 2023, 11, 3]",
				outcomeOf(step, () -> step.update(StepType.EXPERIENCE, "  De\u0301veloppeur ", " Rennes ", "One\r\nTwo ",
						2021, 2, 2023, 11)));
	}

	@Test
	void clearsAbsentOptionals() {
		HomeStep step = storedStep();

		assertEquals("accepted | [41, EXPERIENCE, Developer, null, null, 2021, null, null, null, 3]",
				outcomeOf(step, () -> step.update(StepType.EXPERIENCE, "Developer", null, null, 2021, null, null, null)));
	}

	// The other values are valid and differ from the stored ones: a value copied
	// before the refusal would show. The detail has one character more than the
	// limit; the order of the dates is the last rule checked.
	@ParameterizedTest(name = "{0}")
	@CsvSource({
			"detail, step.detail: too_long, 1001, 2023",
			"end year, step.endYear: end_before_start, 1000, 2020" })
	void refusedValueChangesNothing(String value, String violation, int detailLength, Integer endYear) {
		HomeStep step = storedStep();

		assertEquals(violation + " | [41, EDUCATION, Computer science degree, Nantes, First line, 2018, 5, 2019, 6, 3]",
				outcomeOf(step, () -> step.update(StepType.EXPERIENCE, "Developer", "Rennes", "D".repeat(detailLength),
						2021, 2, endYear, 11)));
	}

	@Test
	void movesToThePosition() {
		HomeStep step = storedStep();

		assertEquals("accepted | [41, EDUCATION, Computer science degree, Nantes, First line, 2018, 5, 2019, 6, 7]",
				outcomeOf(step, () -> step.moveTo(7)));
	}

	@Test
	void refusedPositionChangesNothing() {
		HomeStep step = storedStep();

		assertEquals("step.position: out_of_range"
				+ " | [41, EDUCATION, Computer science degree, Nantes, First line, 2018, 5, 2019, 6, 3]",
				outcomeOf(step, () -> step.moveTo(-1)));
	}

	// The constructor refuses an end before the start, but the schema does not
	// compare them, so a row written by hand can hold one. Hibernate sets the
	// fields without the constructor, as here. Such a step must still move, or it
	// would block the deletion and the ordering of all the others.
	@Test
	void movesAStepThatBreaksAnotherRule() {
		HomeStep step = storedStep();
		ReflectionTestUtils.setField(step, "endYear", 2010);

		assertEquals("accepted | [41, EDUCATION, Computer science degree, Nantes, First line, 2018, 5, 2010, 6, 7]",
				outcomeOf(step, () -> step.moveTo(7)));
	}

	/** A step with an id, as if it had been read from the database. */
	private static HomeStep storedStep() {
		HomeStep step = new HomeStep(StepType.EDUCATION, "Computer science degree", "Nantes", "First line", 2018, 5,
				2019, 6, 3);
		ReflectionTestUtils.setField(step, "id", 41L);
		return step;
	}

	/**
	 * "accepted", the message of the violation, or the whole cause chain of any
	 * other exception, then the values of the step after the call.
	 */
	private static String outcomeOf(HomeStep step, Runnable change) {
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
		return outcome + " | " + Arrays.asList(step.id(), step.type(), step.title(), step.place(), step.detail(),
				step.startYear(), step.startMonth(), step.endYear(), step.endMonth(), step.position());
	}

}
