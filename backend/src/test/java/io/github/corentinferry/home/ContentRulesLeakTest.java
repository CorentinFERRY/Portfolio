package io.github.corentinferry.home;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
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
 * R11: a refused value never leaves the rules, neither in the violation nor
 * in the output. The witness is fixed and starts with a marker; it is
 * searched whole, by marker and by a fragment of its suffix, ignoring case.
 * Case names never quote it, and failure messages mask it.
 */
@ExtendWith(OutputCaptureExtension.class)
class ContentRulesLeakTest {

	private static final String FIELD = "profile.leak";
	private static final String MARKER = "rq11bprobe";
	private static final String WITNESS = MARKER + "-Q7xK2m";
	private static final String FRAGMENT = "Q7xK2";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void violationLeaksNothing(ContentRule expected, Supplier<String> call, CapturedOutput output) {
		ContentRuleViolation violation = violationOf(call);

		assertEquals(expected, violation.rule(), "rule");
		// Not assertNull: its failure message would print the cause, whose own
		// message may quote the value (observed under MH80).
		assertTrue(violation.getCause() == null, () -> "cause: " + masked(causeChain(violation.getCause())));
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

	static Stream<Arguments> violationLeaksNothing() {
		return Stream.of(
				leak(ContentRule.TOO_LONG, () -> ContentRules.requiredLine(FIELD, WITNESS, 5)),
				leak(ContentRule.LINE_BREAK, () -> ContentRules.requiredLine(FIELD, WITNESS + "\n" + WITNESS, 80)),
				leak(ContentRule.CARRIAGE_RETURN, () -> ContentRules.requiredText(FIELD, WITNESS + "\r" + WITNESS, 80)),
				leak(ContentRule.CONTROL_CHARACTER, () -> ContentRules.requiredLine(FIELD, WITNESS + "\u0000", 80)),
				leak(ContentRule.FORMAT_CHARACTER, () -> ContentRules.requiredLine(FIELD, WITNESS + "​", 80)),
				leak(ContentRule.LONE_SURROGATE, () -> ContentRules.requiredLine(FIELD, WITNESS + "\uD800", 80)),
				leak(ContentRule.LINE_SEPARATOR, () -> ContentRules.requiredText(FIELD, WITNESS + " ", 80)),
				leak(ContentRule.NOT_A_URL,
						() -> ContentRules.optionalLinkedIn(FIELD, "https://www.linkedin.com/in/" + WITNESS + "|x")),
				leak(ContentRule.NOT_HTTPS,
						() -> ContentRules.optionalLinkedIn(FIELD, "http://www.linkedin.com/in/" + WITNESS)),
				leak(ContentRule.USER_INFO,
						() -> ContentRules.optionalLinkedIn(FIELD, "https://" + WITNESS + "@www.linkedin.com/in/x")),
				leak(ContentRule.LINKEDIN_HOST,
						() -> ContentRules.optionalLinkedIn(FIELD, "https://" + WITNESS + ".example/in/x")),
				leak(ContentRule.LINKEDIN_PATH,
						() -> ContentRules.optionalLinkedIn(FIELD, "https://www.linkedin.com/" + WITNESS)),
				leak(ContentRule.RELATIVE_PATH, () -> ContentRules.optionalCvLink(FIELD, "/" + WITNESS + "/../cv.pdf")),
				leak(ContentRule.EMAIL, () -> ContentRules.email(FIELD, WITNESS + "@@example.com")));
	}

	private static Arguments leak(ContentRule rule, Supplier<String> call) {
		return arguments(named(rule.code(), rule), call);
	}

	private static ContentRuleViolation violationOf(Supplier<String> call) {
		try {
			call.get();
		}
		catch (ContentRuleViolation violation) {
			return violation;
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + masked(causeChain(other)));
		}
		return fail("expected a ContentRuleViolation, nothing was thrown");
	}

	private static String stackTraceOf(Throwable throwable) {
		StringWriter trace = new StringWriter();
		throwable.printStackTrace(new PrintWriter(trace));
		return trace.toString();
	}

	private static String causeChain(Throwable throwable) {
		StringBuilder chain = new StringBuilder();
		for (Throwable current = throwable; current != null; current = current.getCause()) {
			if (!chain.isEmpty()) {
				chain.append(" <- ");
			}
			chain.append(current);
		}
		return chain.toString();
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
