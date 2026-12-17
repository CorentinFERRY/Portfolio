package io.github.corentinferry.home;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import static io.github.corentinferry.home.SeedJson.replacing;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * R109: an initial content that is refused never leaks a value, whoever
 * refuses it: the parser, the mapper or a content rule. One test per place, so
 * that a leak in one never hides another. The text witness is fixed and starts
 * with a marker; it is searched whole, by marker and by a fragment, ignoring
 * case. The refused number has nine digits, too rare to be a line number or a
 * time. Case names never quote a witness, and failure messages mask it. The
 * messages themselves are checked by HomeSeedReaderTest.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeSeedReaderLeakTest {

	private static final String MARKER = "rq11bseed";
	private static final String FRAGMENT = "V8nQ4";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "z";
	private static final int NUMBER = 736_451_928;
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT) + "|" + NUMBER,
			Pattern.CASE_INSENSITIVE);

	private final HomeSeedReader reader = new HomeSeedReader();

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void exceptionTextHoldsNothing(UnaryOperator<String> edit) {
		HomeSeedException refused = refusalOf(edit);

		Map<String, String> places = new LinkedHashMap<>();
		places.put("message", refused.getMessage());
		places.put("toString", refused.toString());
		places.put("stack trace", stackTraceOf(refused));
		assertFalse(places.isEmpty(), "places to search");
		for (Map.Entry<String, String> place : places.entrySet()) {
			assertFalse(holdsWitness(place.getValue()),
					() -> place.getKey() + " holds a part of the witness: " + masked(place.getValue()));
		}
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void exceptionHasNoCause(UnaryOperator<String> edit) {
		HomeSeedException refused = refusalOf(edit);

		// Not assertNull: its failure message would print the cause, whose own
		// message may quote the value.
		assertTrue(refused.getCause() == null, () -> "cause: " + masked(FailureChains.causeChain(refused.getCause())));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void exceptionSuppressesNothing(UnaryOperator<String> edit) {
		HomeSeedException refused = refusalOf(edit);

		assertEquals(0, refused.getSuppressed().length, "suppressed exceptions");
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("refusals")
	void outputHoldsNothing(UnaryOperator<String> edit, CapturedOutput output) {
		refusalOf(edit);

		assertFalse(holdsWitness(output.getAll()),
				() -> "captured output holds a part of the witness: " + masked(output.getAll()));
	}

	/** This cause would hold the path of the file only, but a refusal has no cause, whatever its origin. */
	@Test
	void missingFileHasNoCause() {
		HomeSeedException refused = refusalOf(new ClassPathResource("home/absent.json"));

		assertTrue(refused.getCause() == null, () -> "cause: " + masked(FailureChains.causeChain(refused.getCause())));
	}

	static Stream<Arguments> refusals() {
		return Stream.of(
				refusal("text too long", replacing("\"Fake step A\"", quoted(WITNESS.repeat(8)))),
				refusal("duplicate bubble",
						replacing("\"Fake tool A\", \"Fake tool B\"", quoted(WITNESS) + ", " + quoted(WITNESS))),
				refusal("unknown field", replacing("\"status\":", quoted(WITNESS) + ": 1, \"status\":")),
				refusal("unknown group", replacing("\"QUALITY\":", quoted(WITNESS) + ": [], \"QUALITY\":")),
				refusal("duplicate key", replacing("\"Fake location\"",
						quoted(WITNESS) + ", \"location\": " + quoted(WITNESS))),
				refusal("text for an integer", replacing("\"startMonth\": 2", "\"startMonth\": " + quoted(WITNESS))),
				refusal("number for a text", replacing("\"Fake place A\"", String.valueOf(NUMBER))),
				refusal("unknown code", replacing("\"EDUCATION\"", quoted(WITNESS))),
				refusal("word without quotes", replacing("\"Fake place A\"", WITNESS)),
				refusal("text after the document", json -> json + WITNESS));
	}

	private static Arguments refusal(String name, UnaryOperator<String> edit) {
		return arguments(named(name, edit));
	}

	private static String quoted(String text) {
		return "\"" + text + "\"";
	}

	private HomeSeedException refusalOf(UnaryOperator<String> edit) {
		return refusalOf(SeedJson.edited(edit));
	}

	private HomeSeedException refusalOf(Resource file) {
		try {
			reader.read(file);
		}
		catch (HomeSeedException refused) {
			return refused;
		}
		catch (RuntimeException other) {
			return fail("expected a HomeSeedException, got " + masked(FailureChains.causeChain(other)));
		}
		return fail("expected a HomeSeedException, nothing was thrown");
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
