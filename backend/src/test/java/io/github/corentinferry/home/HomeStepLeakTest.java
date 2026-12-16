package io.github.corentinferry.home;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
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
 * R70: a step that is refused never leaks a value, whatever the refused
 * field. One test per place, so that a leak in one never hides another. The
 * refused value itself holds a witness, and so do the other texts. The text
 * witness is fixed and starts with a marker; it is searched whole, by marker
 * and by a fragment, ignoring case. A refused number is a fixed one of nine
 * digits, too rare to be a line number or a time. Case names never quote a
 * witness, and failure messages mask it. The field and the rule are checked
 * by HomeStepTest.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeStepLeakTest {

	private static final String MARKER = "rq11bstep";
	private static final String FRAGMENT = "T5mL8";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "z";
	private static final int NUMBER = 918_273_645;
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT) + "|" + NUMBER,
			Pattern.CASE_INSENSITIVE);

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void violationTextHoldsNothing(StepFields refused) {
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
	void violationHasNoCause(StepFields refused) {
		ContentRuleViolation violation = violationOf(refused);

		// Not assertNull: its failure message would print the cause, whose own
		// message may quote the value.
		assertTrue(violation.getCause() == null,
				() -> "cause: " + masked(FailureChains.causeChain(violation.getCause())));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void violationSuppressesNothing(StepFields refused) {
		ContentRuleViolation violation = violationOf(refused);

		assertEquals(0, violation.getSuppressed().length, "suppressed exceptions");
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void outputHoldsNothing(StepFields refused, CapturedOutput output) {
		violationOf(refused);

		assertFalse(holdsWitness(output.getAll()),
				() -> "captured output holds a part of the witness: " + masked(output.getAll()));
	}

	static Stream<Arguments> refusals() {
		return Stream.of(
				refusal("missing type", fields -> fields.type = null),
				refusal("title too long", fields -> fields.title = WITNESS.repeat(8)),
				refusal("place with a line break", fields -> fields.place = WITNESS + "\n" + WITNESS),
				refusal("detail too long", fields -> fields.detail = WITNESS.repeat(63)),
				refusal("start year out of range", fields -> fields.startYear = NUMBER),
				refusal("end month out of range", fields -> fields.endMonth = NUMBER),
				refusal("end month without a year", fields -> fields.endYear = null),
				refusal("negative position", fields -> fields.position = -NUMBER),
				// A valid year is too common to be a witness: only the texts hold one here.
				refusal("end before the start", fields -> fields.endYear = 2017));
	}

	private static Arguments refusal(String name, Consumer<StepFields> change) {
		StepFields fields = StepFields.valid().with(valid -> {
			valid.title = WITNESS;
			valid.place = WITNESS;
			valid.detail = WITNESS;
		});
		return arguments(named(name, fields.with(change)));
	}

	private static ContentRuleViolation violationOf(StepFields refused) {
		try {
			refused.build();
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
