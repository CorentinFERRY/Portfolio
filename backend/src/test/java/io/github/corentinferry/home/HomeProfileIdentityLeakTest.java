package io.github.corentinferry.home;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * R26: a full name or a GitHub link the profile refuses never leaves it. The
 * field and the rule are checked first: they prove that the refusal took
 * place, and for the expected reason (lesson 9). The witness is fixed and
 * starts with a marker; it is searched whole, by marker and by a fragment of
 * its suffix, ignoring case. Case names never quote it, and failure messages
 * mask it.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeProfileIdentityLeakTest {

	private static final String MARKER = "rq11didentity";
	private static final String FRAGMENT = "H5tN2";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "x";
	private static final int MAX_FULL_NAME = 80;
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void identityViolationLeaksNothing(ContentRule expected, String field, Consumer<ProfileFields> change,
			CapturedOutput output) {
		ContentRuleViolation violation = violationOf(ProfileFields.valid().with(change));

		assertEquals(List.of(field, expected), List.of(violation.field(), violation.rule()), "field and rule");
		// Not assertNull: its failure message would print the cause, whose own
		// message may quote the value.
		assertTrue(violation.getCause() == null, () -> "cause: " + masked(FailureChains.causeChain(violation.getCause())));
		assertEquals(0, violation.getSuppressed().length, "suppressed exceptions");

		Map<String, String> places = new LinkedHashMap<>();
		places.put("message", violation.getMessage());
		places.put("toString", violation.toString());
		places.put("stack trace", stackTraceOf(violation));
		places.put("captured output", output.getAll());
		assertFalse(places.isEmpty(), "places to search");
		for (Map.Entry<String, String> place : places.entrySet()) {
			String text = String.valueOf(place.getValue()).toLowerCase(Locale.ROOT);
			for (String secret : new String[] { WITNESS, MARKER, FRAGMENT }) {
				assertFalse(text.contains(secret.toLowerCase(Locale.ROOT)),
						() -> place.getKey() + " holds a part of the witness: " + masked(place.getValue()));
			}
		}
	}

	static Stream<Arguments> identityViolationLeaksNothing() {
		return Stream.of(
				// One code point over the maximum, so that a maximum moved by one lets the name through.
				leak(ContentRule.TOO_LONG, "profile.fullName",
						fields -> fields.fullName = WITNESS + "a".repeat(MAX_FULL_NAME + 1 - WITNESS.length())),
				leak(ContentRule.LINE_BREAK, "profile.fullName", fields -> fields.fullName = WITNESS + "\n" + WITNESS),
				leak(ContentRule.GITHUB_HOST, "profile.githubUrl",
						fields -> fields.githubUrl = "https://" + WITNESS + ".example/x"),
				leak(ContentRule.GITHUB_PATH, "profile.githubUrl",
						fields -> fields.githubUrl = "https://github.com/" + WITNESS + "/x"));
	}

	private static Arguments leak(ContentRule rule, String field, Consumer<ProfileFields> change) {
		return arguments(named(field + " " + rule.code(), rule), field, change);
	}

	private static ContentRuleViolation violationOf(ProfileFields fields) {
		try {
			fields.build();
		}
		catch (ContentRuleViolation violation) {
			return violation;
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + masked(FailureChains.causeChain(other)));
		}
		return fail("expected a ContentRuleViolation, nothing was thrown");
	}

	private static String stackTraceOf(Throwable throwable) {
		StringWriter trace = new StringWriter();
		throwable.printStackTrace(new PrintWriter(trace));
		return trace.toString();
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
