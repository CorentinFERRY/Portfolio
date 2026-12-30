package io.github.corentinferry.home;

import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R5 of slice 11d2: the initial content follows the limit of 20 steps, checked
 * before the steps themselves. The numbers are written out, never read from the
 * production constant.
 */
class HomeSeedReaderStepLimitTest {

	private final HomeSeedReader reader = new HomeSeedReader();

	@Test
	void acceptsTwenty() {
		assertEquals("steps: 20", outcome(SeedSteps.sized("Step", 20)));
	}

	@Test
	void refusesTwentyOne() {
		assertEquals("initial home content: steps: limit_reached", outcome(SeedSteps.sized("Step", 21)));
	}

	// 21 elements in all. The refused one comes first, so that any check of the
	// elements made before the limit would answer for it.
	@ParameterizedTest(name = "{0}")
	@CsvSource(quoteCharacter = '\'', value = {
			"broken rule, '{\"type\": \"EDUCATION\", \"title\": \"Step\", \"startYear\": 1949}'",
			"null element, 'null'"})
	void limitComesBeforeTheElements(String name, String element) {
		assertEquals("initial home content: steps: limit_reached",
				outcome(SeedSteps.startingWith(element, "Step", 20)));
	}

	/** The number of steps, the message of the refusal, or the whole cause chain of any other exception. */
	private String outcome(UnaryOperator<String> edit) {
		try {
			return "steps: " + reader.read(SeedJson.edited(edit)).steps().size();
		}
		catch (HomeSeedException refused) {
			return refused.getMessage();
		}
		catch (RuntimeException other) {
			return FailureChains.causeChain(other);
		}
	}

}
