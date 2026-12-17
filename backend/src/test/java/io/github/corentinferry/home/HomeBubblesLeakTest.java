package io.github.corentinferry.home;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R52: a duplicate label that is refused never leaks. One test per place, so
 * that a leak in one never hides another. The witness is fixed and starts with
 * a marker; it is searched whole, by marker and by a fragment, ignoring case,
 * since the key is in lower case. Failure messages mask it. The field and the
 * rule are checked by HomeBubblesTest.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeBubblesLeakTest {

	private static final String MARKER = "rq11bbubble";
	private static final String FRAGMENT = "K9vR3";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "z";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	@Test
	void violationTextHoldsNothing() {
		ContentRuleViolation violation = violationOfADuplicate();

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

	@Test
	void violationHasNoCause() {
		ContentRuleViolation violation = violationOfADuplicate();

		// Not assertNull: its failure message would print the cause, whose own
		// message may quote the value.
		assertTrue(violation.getCause() == null,
				() -> "cause: " + masked(FailureChains.causeChain(violation.getCause())));
	}

	@Test
	void violationSuppressesNothing() {
		ContentRuleViolation violation = violationOfADuplicate();

		assertEquals(0, violation.getSuppressed().length, "suppressed exceptions");
	}

	@Test
	void outputHoldsNothing(CapturedOutput output) {
		violationOfADuplicate();

		assertFalse(holdsWitness(output.getAll()),
				() -> "captured output holds a part of the witness: " + masked(output.getAll()));
	}

	private static ContentRuleViolation violationOfADuplicate() {
		List<HomeBubble> bubbles = List.of(
				new HomeBubble(BubbleGroup.TOOL, WITNESS, 0), new HomeBubble(BubbleGroup.TOOL, WITNESS, 1));
		try {
			HomeBubbles.requireDistinct(bubbles);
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
