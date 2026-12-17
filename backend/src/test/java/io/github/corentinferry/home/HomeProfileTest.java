package io.github.corentinferry.home;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * R13 to R17 and R19: the constructor sends every field through its rule,
 * under its own field name, and keeps the value the rule returns. Each test
 * changes one field of a valid profile and holds one decisive assertion; a
 * refusal is compared as the pair of field and rule.
 */
class HomeProfileTest {

	@Test
	void newProfileHasIdOne() {
		assertEquals(1, ProfileFields.valid().build().id());
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void acceptsMaxCodePoints(Consumer<ProfileFields> change) {
		assertAccepted(ProfileFields.valid().with(change));
	}

	static Stream<Arguments> acceptsMaxCodePoints() {
		return Stream.of(
				arguments(change("location, 80", fields -> fields.location = "a".repeat(80))),
				arguments(change("title, 120", fields -> fields.title = "a".repeat(120))),
				arguments(change("presentation, 2000", fields -> fields.presentation = "a".repeat(2000))),
				arguments(change("availabilityNote, 80", fields -> fields.availabilityNote = "a".repeat(80))),
				arguments(change("workRhythm, 200", fields -> fields.workRhythm = "a".repeat(200))));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsOneCodePointOverMax(Consumer<ProfileFields> change, String field) {
		assertEquals(List.of(field, ContentRule.TOO_LONG), outcomeOf(ProfileFields.valid().with(change)));
	}

	static Stream<Arguments> rejectsOneCodePointOverMax() {
		return Stream.of(
				arguments(change("location, 81", fields -> fields.location = "a".repeat(81)), "profile.location"),
				arguments(change("title, 121", fields -> fields.title = "a".repeat(121)), "profile.title"),
				arguments(change("presentation, 2001", fields -> fields.presentation = "a".repeat(2001)),
						"profile.presentation"),
				arguments(change("availabilityNote, 81", fields -> fields.availabilityNote = "a".repeat(81)),
						"profile.availabilityNote"),
				arguments(change("workRhythm, 201", fields -> fields.workRhythm = "a".repeat(201)),
						"profile.workRhythm"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsLineBreak(Consumer<ProfileFields> change, String field) {
		assertEquals(List.of(field, ContentRule.LINE_BREAK), outcomeOf(ProfileFields.valid().with(change)));
	}

	static Stream<Arguments> rejectsLineBreak() {
		return Stream.of(
				arguments(change("location", fields -> fields.location = "a\nb"), "profile.location"),
				arguments(change("title", fields -> fields.title = "a\nb"), "profile.title"),
				arguments(change("availabilityNote", fields -> fields.availabilityNote = "a\nb"),
						"profile.availabilityNote"),
				arguments(change("workRhythm", fields -> fields.workRhythm = "a\nb"), "profile.workRhythm"));
	}

	@Test
	void keepsLineBreakInPresentation() {
		assertEquals("first\nsecond",
				ProfileFields.valid().with(fields -> fields.presentation = "first\nsecond").build().presentation());
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsByTheFieldRule(Consumer<ProfileFields> change, String field, ContentRule rule) {
		assertEquals(List.of(field, rule), outcomeOf(ProfileFields.valid().with(change)));
	}

	static Stream<Arguments> rejectsByTheFieldRule() {
		return Stream.of(
				arguments(change("email, two at signs", fields -> fields.email = "someone@@example.com"),
						"profile.email", ContentRule.EMAIL),
				arguments(change("linkedin, other host", fields -> fields.linkedin = "https://example.com/in/someone"),
						"profile.linkedin", ContentRule.LINKEDIN_HOST),
				arguments(change("cvLink, parent segment", fields -> fields.cvLink = "/../cv.pdf"),
						"profile.cvLink", ContentRule.RELATIVE_PATH));
	}

	// Every value differs from the one of the valid profile, so that a value
	// stored in the wrong field is seen.
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void storesNormalizedValue(Consumer<ProfileFields> change, Function<HomeProfile, String> read, String expected) {
		assertEquals(expected, read.apply(ProfileFields.valid().with(change).build()));
	}

	static Stream<Arguments> storesNormalizedValue() {
		return Stream.of(
				arguments(change("location", fields -> fields.location = "  Rennes  "),
						read(HomeProfile::location), "Rennes"),
				arguments(change("title", fields -> fields.title = " Java developer "),
						read(HomeProfile::title), "Java developer"),
				arguments(change("presentation", fields -> fields.presentation = "\n Hello\nworld \n"),
						read(HomeProfile::presentation), "Hello\nworld"),
				arguments(change("availabilityNote", fields -> fields.availabilityNote = " From March "),
						read(HomeProfile::availabilityNote), "From March"),
				arguments(change("workRhythm", fields -> fields.workRhythm = " One week each "),
						read(HomeProfile::workRhythm), "One week each"),
				arguments(change("email", fields -> fields.email = " other@example.org "),
						read(HomeProfile::email), "other@example.org"),
				arguments(change("linkedin", fields -> fields.linkedin = " https://linkedin.com/in/other "),
						read(HomeProfile::linkedin), "https://linkedin.com/in/other"),
				arguments(change("cvLink", fields -> fields.cvLink = " /files/cv-2026.pdf "),
						read(HomeProfile::cvLink), "/files/cv-2026.pdf"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsMissingRequiredValue(Consumer<ProfileFields> change, String field) {
		assertEquals(List.of(field, ContentRule.MISSING), outcomeOf(ProfileFields.valid().with(change)));
	}

	static Stream<Arguments> rejectsMissingRequiredValue() {
		return Stream.of(
				arguments(change("status", fields -> fields.status = null), "profile.status"),
				arguments(change("availability", fields -> fields.availability = null), "profile.availability"),
				arguments(change("location", fields -> fields.location = null), "profile.location"),
				arguments(change("title", fields -> fields.title = null), "profile.title"),
				arguments(change("presentation", fields -> fields.presentation = null), "profile.presentation"),
				arguments(change("email", fields -> fields.email = null), "profile.email"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void keepsAbsentOptionalValue(Consumer<ProfileFields> change, Function<HomeProfile, String> read) {
		assertNull(read.apply(ProfileFields.valid().with(change).build()));
	}

	static Stream<Arguments> keepsAbsentOptionalValue() {
		return Stream.of(
				arguments(change("availabilityNote", fields -> fields.availabilityNote = null),
						read(HomeProfile::availabilityNote)),
				arguments(change("workRhythm", fields -> fields.workRhythm = null), read(HomeProfile::workRhythm)),
				arguments(change("linkedin", fields -> fields.linkedin = null), read(HomeProfile::linkedin)),
				arguments(change("cvLink", fields -> fields.cvLink = null), read(HomeProfile::cvLink)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsEmptyOptionalValue(Consumer<ProfileFields> change, String field) {
		assertEquals(List.of(field, ContentRule.BLANK), outcomeOf(ProfileFields.valid().with(change)));
	}

	static Stream<Arguments> rejectsEmptyOptionalValue() {
		return Stream.of(
				arguments(change("availabilityNote", fields -> fields.availabilityNote = ""),
						"profile.availabilityNote"),
				arguments(change("workRhythm", fields -> fields.workRhythm = ""), "profile.workRhythm"),
				arguments(change("linkedin", fields -> fields.linkedin = ""), "profile.linkedin"),
				arguments(change("cvLink", fields -> fields.cvLink = ""), "profile.cvLink"));
	}

	private static Named<Consumer<ProfileFields>> change(String name, Consumer<ProfileFields> change) {
		return named(name, change);
	}

	private static Function<HomeProfile, String> read(Function<HomeProfile, String> accessor) {
		return accessor;
	}

	private static void assertAccepted(ProfileFields fields) {
		try {
			fields.build();
		}
		catch (RuntimeException refused) {
			fail("expected the profile to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	/** The field and rule of the violation, or a marker when nothing was thrown. */
	private static List<Object> outcomeOf(ProfileFields fields) {
		try {
			fields.build();
		}
		catch (ContentRuleViolation violation) {
			return List.of(violation.field(), violation.rule());
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + FailureChains.causeChain(other));
		}
		return List.of("nothing thrown");
	}

}
