package io.github.corentinferry.home;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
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
 * R89: a hobby that is refused never leaks a value, whatever the refused
 * field. One test per place, so that a leak in one never hides another. The
 * refused value itself holds a witness, and so do the other texts. The text
 * witness is fixed and starts with a marker; it is searched whole, by marker
 * and by a fragment, ignoring case. A refused position is a fixed number of
 * nine digits, too rare to be a line number or a time. Case names never quote
 * a witness, and failure messages mask it. The field and the rule are checked
 * by HomeHobbyTest.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeHobbyLeakTest {

	private static final String MARKER = "rq11bhobby";
	private static final String FRAGMENT = "J3cP6";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "z";
	private static final int NUMBER = 827_364_519;
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT) + "|" + NUMBER,
			Pattern.CASE_INSENSITIVE);

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void violationTextHoldsNothing(Supplier<HomeHobby> refused) {
		ContentRuleViolation violation = violationOf(refused);

		Map<String, String> places = new LinkedHashMap<>();
		places.put("message", violation.getMessage());
		places.put("toString", violation.toString());
		places.put("stack trace", stackTraceOf(violation));
		assertFalse(places.isEmpty(), "places to search");
		for (Map.Entry<String, String> place : places.entrySet()) {
			assertFalse(holdsWitness(place.getValue()),
					() -> place.getKey() + " holds a part of the witness: " + masked(place.getValue()));
		}
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void violationHasNoCause(Supplier<HomeHobby> refused) {
		ContentRuleViolation violation = violationOf(refused);

		// Not assertNull: its failure message would print the cause, whose own
		// message may quote the value.
		assertTrue(violation.getCause() == null,
				() -> "cause: " + masked(FailureChains.causeChain(violation.getCause())));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void violationSuppressesNothing(Supplier<HomeHobby> refused) {
		ContentRuleViolation violation = violationOf(refused);

		assertEquals(0, violation.getSuppressed().length, "suppressed exceptions");
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void outputHoldsNothing(Supplier<HomeHobby> refused, CapturedOutput output) {
		violationOf(refused);

		assertFalse(holdsWitness(output.getAll()),
				() -> "captured output holds a part of the witness: " + masked(output.getAll()));
	}

	static Stream<Arguments> refusals() {
		return Stream.of(
				refusal("title too long", () -> new HomeHobby(WITNESS.repeat(5), WITNESS, 1)),
				refusal("title with a line break", () -> new HomeHobby(WITNESS + "\n" + WITNESS, WITNESS, 1)),
				refusal("description too long", () -> new HomeHobby(WITNESS, WITNESS.repeat(59), 1)),
				refusal("negative position", () -> new HomeHobby(WITNESS, WITNESS, -NUMBER)));
	}

	private static Arguments refusal(String name, Supplier<HomeHobby> refused) {
		return arguments(named(name, refused));
	}

	private static ContentRuleViolation violationOf(Supplier<HomeHobby> refused) {
		try {
			refused.get();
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

	private static boolean holdsWitness(String text) {
		return SECRETS.matcher(String.valueOf(text)).find();
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
