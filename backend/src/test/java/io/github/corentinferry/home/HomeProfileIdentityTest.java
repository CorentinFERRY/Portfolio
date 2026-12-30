package io.github.corentinferry.home;

import java.util.List;
import java.util.stream.Stream;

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
 * R23 to R25: the full name is a required line of at most 80 code points, the
 * GitHub link an optional link checked by its own rule. Both are stored in
 * their normalized form, under their own field name.
 */
class HomeProfileIdentityTest {

	private static final String FULL_NAME = "profile.fullName";
	private static final String GITHUB_URL = "profile.githubUrl";

	// R23
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsFullName(String fullName, ContentRule rule) {
		assertEquals(List.of(FULL_NAME, rule), outcomeOf(ProfileFields.valid().with(fields -> fields.fullName = fullName)));
	}

	static Stream<Arguments> rejectsFullName() {
		return Stream.of(
				arguments(named("absent", null), ContentRule.MISSING),
				arguments(named("empty", ""), ContentRule.BLANK),
				arguments(named("blank", "   "), ContentRule.BLANK),
				arguments(named("line feed", "Jane\nExample"), ContentRule.LINE_BREAK),
				arguments(named("81 code points", "a".repeat(81)), ContentRule.TOO_LONG));
	}

	// R23
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void acceptsFullNameAtLimit(String fullName) {
		assertEquals(fullName, accepted(ProfileFields.valid().with(fields -> fields.fullName = fullName)).fullName());
	}

	static Stream<Arguments> acceptsFullNameAtLimit() {
		return Stream.of(
				arguments(named("80 ASCII letters", "a".repeat(80))),
				arguments(named("80 emojis outside the BMP", "😀".repeat(80))));
	}

	// R24: edges stripped, and the decomposed accent composed (NFC).
	@Test
	void storesNormalizedFullName() {
		assertEquals("Amélie Example",
				accepted(ProfileFields.valid().with(fields -> fields.fullName = " Ame\u0301lie Example ")).fullName());
	}

	// R25
	@Test
	void keepsAbsentGitHubUrl() {
		assertNull(accepted(ProfileFields.valid().with(fields -> fields.githubUrl = null)).githubUrl());
	}

	// R25
	@Test
	void rejectsEmptyGitHubUrl() {
		assertEquals(List.of(GITHUB_URL, ContentRule.BLANK),
				outcomeOf(ProfileFields.valid().with(fields -> fields.githubUrl = "")));
	}

	// R25: the rule of the link is the GitHub one, under the field of the link.
	@Test
	void rejectsGitHubUrlByItsRule() {
		assertEquals(List.of(GITHUB_URL, ContentRule.GITHUB_HOST),
				outcomeOf(ProfileFields.valid().with(fields -> fields.githubUrl = "https://www.github.com/someone")));
	}

	// R25
	@Test
	void storesNormalizedGitHubUrl() {
		assertEquals("https://github.com/other",
				accepted(ProfileFields.valid().with(fields -> fields.githubUrl = " https://github.com/other ")).githubUrl());
	}

	private static HomeProfile accepted(ProfileFields fields) {
		try {
			return fields.build();
		}
		catch (RuntimeException refused) {
			return fail("expected the profile to be accepted, got " + FailureChains.causeChain(refused));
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
