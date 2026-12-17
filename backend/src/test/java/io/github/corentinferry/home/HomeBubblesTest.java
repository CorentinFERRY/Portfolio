package io.github.corentinferry.home;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R49 to R51: two bubbles of a list are duplicates when they share the group
 * and the label key, wherever they stand. Each test holds one decisive
 * assertion; a refusal is compared as the pair of field and rule code, both
 * written out.
 */
class HomeBubblesTest {

	private static final List<String> DUPLICATE = List.of("bubble.label", "duplicate");
	private static final List<String> ACCEPTED = List.of("nothing thrown");

	// R49: duplicates are refused

	@Test
	void rejectsSameLabelInOneGroup() {
		assertEquals(DUPLICATE, outcomeOf(bubble(BubbleGroup.TOOL, "Git"), bubble(BubbleGroup.TOOL, "Git")));
	}

	@Test
	void rejectsCaseVariantInOneGroup() {
		assertEquals(DUPLICATE, outcomeOf(bubble(BubbleGroup.TOOL, "Git"), bubble(BubbleGroup.TOOL, "GIT")));
	}

	@Test
	void rejectsDuplicateSeparatedByAnotherBubble() {
		assertEquals(DUPLICATE, outcomeOf(bubble(BubbleGroup.TOOL, "Git"), bubble(BubbleGroup.LANGUAGE, "Java"),
				bubble(BubbleGroup.TOOL, "Git")));
	}

	// R50: any other list is accepted

	@Test
	void acceptsSameLabelInTwoGroups() {
		assertEquals(ACCEPTED, outcomeOf(bubble(BubbleGroup.TOOL, "Git"), bubble(BubbleGroup.LANGUAGE, "Git")));
	}

	@Test
	void acceptsDistinctLabelsInOneGroup() {
		assertEquals(ACCEPTED, outcomeOf(bubble(BubbleGroup.TOOL, "Git"), bubble(BubbleGroup.TOOL, "Maven")));
	}

	@Test
	void acceptsNoBubble() {
		assertEquals(ACCEPTED, outcomeOf());
	}

	@Test
	void acceptsSingleBubble() {
		assertEquals(ACCEPTED, outcomeOf(bubble(BubbleGroup.TOOL, "Git")));
	}

	// R51: null is a programming error, not a content error. The exact message
	// tells the explicit check from the exception the loop would throw anyway.

	@Test
	void failsOnNullList() {
		assertEquals("bubbles", assertThrows(NullPointerException.class,
				() -> HomeBubbles.requireDistinct(null)).getMessage());
	}

	@Test
	void failsOnNullBubble() {
		List<HomeBubble> bubbles = Collections.singletonList(null);

		assertEquals("bubble", assertThrows(NullPointerException.class,
				() -> HomeBubbles.requireDistinct(bubbles)).getMessage());
	}

	private static HomeBubble bubble(BubbleGroup group, String label) {
		return new HomeBubble(group, label, 0);
	}

	/** The field and rule code of the violation, or a marker when nothing was thrown. */
	private static List<String> outcomeOf(HomeBubble... bubbles) {
		try {
			HomeBubbles.requireDistinct(List.of(bubbles));
		}
		catch (ContentRuleViolation violation) {
			return List.of(violation.field(), violation.rule().code());
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + FailureChains.causeChain(other));
		}
		return ACCEPTED;
	}

}
