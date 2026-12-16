package io.github.corentinferry.home;

import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R83 to R88: the constructor sends every value through its rule, under its
 * own field name, and keeps the normalized texts. Each test holds one
 * decisive assertion; a refusal is compared as the pair of field and rule
 * code, both written out.
 */
class HomeHobbyTest {

	private static final String SMILE = "😀";
	// On one line, so that only the test about line feeds depends on them.
	private static final String TITLE = "Reading";
	private static final String DESCRIPTION = "Mostly novels";

	/** The text fields, with their limit in code points written out. */
	enum TextField {

		TITLE("hobby.title", 80, value -> new HomeHobby(value, HomeHobbyTest.DESCRIPTION, 1), HomeHobby::title),
		DESCRIPTION("hobby.description", 1000, value -> new HomeHobby(HomeHobbyTest.TITLE, value, 1),
				HomeHobby::description);

		final String field;
		final int max;
		final Function<String, HomeHobby> builder;
		final Function<HomeHobby, String> getter;

		TextField(String field, int max, Function<String, HomeHobby> builder, Function<HomeHobby, String> getter) {
			this.field = field;
			this.max = max;
			this.builder = builder;
			this.getter = getter;
		}

	}

	@Test
	void rejectsMissingTitle() {
		assertEquals(List.of("hobby.title", "missing"), outcomeOf(null, DESCRIPTION, 1));
	}

	@Test
	void rejectsBlankTitle() {
		assertEquals(List.of("hobby.title", "blank"), outcomeOf("   ", DESCRIPTION, 1));
	}

	@Test
	void rejectsLineBreakInTitle() {
		assertEquals(List.of("hobby.title", "line_break"), outcomeOf("a\nb", DESCRIPTION, 1));
	}

	@Test
	void rejectsMissingDescription() {
		assertEquals(List.of("hobby.description", "missing"), outcomeOf(TITLE, null, 1));
	}

	@Test
	void rejectsBlankDescription() {
		assertEquals(List.of("hobby.description", "blank"), outcomeOf(TITLE, "", 1));
	}

	@Test
	void keepsLineBreaksInDescription() {
		assertEquals("a\nb", accepted(TITLE, "a\r\nb", 1).description());
	}

	// One emoji is one code point and two UTF-16 units: a length counted in
	// char would refuse it.
	@ParameterizedTest(name = "{0}")
	@EnumSource(TextField.class)
	void acceptsMaxCodePoints(TextField text) {
		String longest = SMILE.repeat(text.max);

		assertEquals(longest, storedText(text, longest));
	}

	@ParameterizedTest(name = "{0}")
	@EnumSource(TextField.class)
	void rejectsOneCodePointOverMax(TextField text) {
		String tooLong = "a".repeat(text.max + 1);

		assertEquals(List.of(text.field, "too_long"), outcomeOf(text, tooLong));
	}

	// The raw value has spaces at both edges and a decomposed e acute.
	@ParameterizedTest(name = "{0}")
	@EnumSource(TextField.class)
	void storesNormalizedText(TextField text) {
		assertEquals("Café", storedText(text, "  Café  "));
	}

	@Test
	void acceptsPositionZero() {
		assertEquals(0, accepted(TITLE, DESCRIPTION, 0).position());
	}

	@Test
	void rejectsNegativePosition() {
		assertEquals(List.of("hobby.position", "out_of_range"), outcomeOf(TITLE, DESCRIPTION, -1));
	}

	private static HomeHobby accepted(String title, String description, int position) {
		try {
			return new HomeHobby(title, description, position);
		}
		catch (RuntimeException refused) {
			return fail("expected the hobby to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	private static String storedText(TextField text, String value) {
		try {
			return text.getter.apply(text.builder.apply(value));
		}
		catch (RuntimeException refused) {
			return fail("expected the hobby to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	private static List<String> outcomeOf(String title, String description, int position) {
		return outcomeOf(() -> new HomeHobby(title, description, position));
	}

	private static List<String> outcomeOf(TextField text, String value) {
		return outcomeOf(() -> text.builder.apply(value));
	}

	/** The field and rule code of the violation, or a marker when nothing was thrown. */
	private static List<String> outcomeOf(Runnable construction) {
		try {
			construction.run();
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
