package io.github.corentinferry.home;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R60 and R61 of slice 11d: renaming and moving a bubble are all or nothing. A
 * refused value leaves every value of the bubble as it was.
 *
 * <p>Plain Java, without a database: a rollback cannot hide a partial change
 * here. Each test holds one assertion, on the outcome of the call followed by
 * every value of the bubble: id, group, label, label key, position. The
 * expected texts are written out in full.
 */
class HomeBubbleUpdateTest {

	// The new label has outer spaces and a decomposed accent (e, then U+0301):
	// the bubble must hold the normalized label, and a key made from it.
	@Test
	void renamesLabelAndKey() {
		HomeBubble bubble = storedBubble();

		assertEquals("accepted | [41, OTHER_HOBBY, Randonn\u00e9e \u00c9questre, randonn\u00e9e \u00e9questre, 3]",
				outcomeOf(bubble, () -> bubble.rename("  Randonne\u0301e \u00c9questre ")));
	}

	// 41 characters, one more than the limit.
	@Test
	void refusedLabelChangesNothing() {
		HomeBubble bubble = storedBubble();

		assertEquals("bubble.label: too_long | [41, OTHER_HOBBY, Lecture, lecture, 3]",
				outcomeOf(bubble, () -> bubble.rename("L".repeat(41))));
	}

	@Test
	void movesToThePosition() {
		HomeBubble bubble = storedBubble();

		assertEquals("accepted | [41, OTHER_HOBBY, Lecture, lecture, 7]",
				outcomeOf(bubble, () -> bubble.moveTo(7)));
	}

	@Test
	void refusedPositionChangesNothing() {
		HomeBubble bubble = storedBubble();

		assertEquals("bubble.position: out_of_range | [41, OTHER_HOBBY, Lecture, lecture, 3]",
				outcomeOf(bubble, () -> bubble.moveTo(-1)));
	}

	/** A bubble with an id, as if it had been read from the database. */
	private static HomeBubble storedBubble() {
		HomeBubble bubble = new HomeBubble(BubbleGroup.OTHER_HOBBY, "Lecture", 3);
		ReflectionTestUtils.setField(bubble, "id", 41L);
		return bubble;
	}

	/**
	 * "accepted", the message of the violation, or the whole cause chain of any
	 * other exception, then the values of the bubble after the call.
	 */
	private static String outcomeOf(HomeBubble bubble, Runnable change) {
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
		return outcome + " | " + Arrays.asList(bubble.id(), bubble.group(), bubble.label(), bubble.labelKey(),
				bubble.position());
	}

}
