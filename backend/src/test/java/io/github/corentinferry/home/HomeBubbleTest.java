package io.github.corentinferry.home;

import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R32 to R38: the constructor sends every value through its rule, under its
 * own field name, keeps the normalized label and derives the key from it.
 * Each test holds one decisive assertion; a refusal is compared as the pair
 * of field and rule code, both written out.
 */
class HomeBubbleTest {

	private static final String SMILE = "😀";

	@Test
	void rejectsMissingGroup() {
		assertEquals(List.of("bubble.group", "missing"), outcomeOf(null, "Git", 1));
	}

	@Test
	void rejectsMissingLabel() {
		assertEquals(List.of("bubble.label", "missing"), outcomeOf(BubbleGroup.TOOL, null, 1));
	}

	@Test
	void rejectsBlankLabel() {
		assertEquals(List.of("bubble.label", "blank"), outcomeOf(BubbleGroup.TOOL, "   ", 1));
	}

	@Test
	void rejectsLineBreakInLabel() {
		assertEquals(List.of("bubble.label", "line_break"), outcomeOf(BubbleGroup.TOOL, "a\nb", 1));
	}

	@Test
	void acceptsLabelOf40CodePoints() {
		assertEquals("a".repeat(40), accepted("a".repeat(40), 1).label());
	}

	// 40 code points, 80 UTF-16 units: a length counted in char would refuse it.
	@Test
	void acceptsLabelOf40Emojis() {
		assertEquals(SMILE.repeat(40), accepted(SMILE.repeat(40), 1).label());
	}

	@Test
	void rejectsLabelOf41CodePoints() {
		assertEquals(List.of("bubble.label", "too_long"), outcomeOf(BubbleGroup.TOOL, "a".repeat(41), 1));
	}

	@Test
	void stripsLabel() {
		assertEquals("Git", accepted("  Git  ", 1).label());
	}

	@Test
	void composesLabelToNfc() {
		assertEquals("Qualité", accepted("Qualité", 1).label());
	}

	@Test
	void labelKeyIsLowerCase() {
		assertEquals("git", accepted("Git", 1).labelKey());
	}

	// Spaces, not accents: the key is composed again after lower casing, which
	// would hide a key taken from a decomposed raw label.
	@Test
	void labelKeyComesFromTheNormalizedLabel() {
		assertEquals("git", accepted("  Git  ", 1).labelKey());
	}

	// In Turkish, an upper case I becomes a dotless i (U+0131).
	@Test
	void labelKeyIgnoresTheDefaultLocale() {
		Locale before = Locale.getDefault();
		try {
			Locale.setDefault(Locale.of("tr", "TR"));

			assertEquals("jira", accepted("JIRA", 1).labelKey());
		}
		finally {
			Locale.setDefault(before);
		}
	}

	// J with a caron has no composed form, its lower case has one: without NFC
	// after lower casing, the same visible label would give two keys.
	@ParameterizedTest(name = "form {index}")
	@ValueSource(strings = { "J̌", "ǰ" })
	void labelKeyIsComposedAfterLowerCasing(String label) {
		assertEquals("ǰ", accepted(label, 1).labelKey());
	}

	@Test
	void acceptsPositionZero() {
		assertEquals(0, accepted("Git", 0).position());
	}

	@Test
	void rejectsNegativePosition() {
		assertEquals(List.of("bubble.position", "out_of_range"), outcomeOf(BubbleGroup.TOOL, "Git", -1));
	}

	private static HomeBubble accepted(String label, int position) {
		try {
			return new HomeBubble(BubbleGroup.TOOL, label, position);
		}
		catch (RuntimeException refused) {
			return fail("expected the bubble to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	/** The field and rule code of the violation, or a marker when nothing was thrown. */
	private static List<String> outcomeOf(BubbleGroup group, String label, int position) {
		try {
			new HomeBubble(group, label, position);
		}
		catch (ContentRuleViolation violation) {
			return List.of(violation.field(), violation.rule().code());
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + FailureChains.causeChain(other));
		}
		return List.of("nothing thrown");
	}

}
