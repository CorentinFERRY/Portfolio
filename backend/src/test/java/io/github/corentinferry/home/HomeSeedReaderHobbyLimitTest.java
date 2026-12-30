package io.github.corentinferry.home;

import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R32 of slice 11d2: the initial content follows the limit of 10 main hobbies,
 * checked before the hobbies themselves. The numbers are written out, never
 * read from the production constant.
 */
class HomeSeedReaderHobbyLimitTest {

	private final HomeSeedReader reader = new HomeSeedReader();

	@Test
	void acceptsTen() {
		assertEquals("main hobbies: 10", outcome(SeedHobbies.sized("Hobby", 10)));
	}

	@Test
	void refusesEleven() {
		assertEquals("initial home content: mainHobbies: limit_reached", outcome(SeedHobbies.sized("Hobby", 11)));
	}

	// 11 elements in all. The refused one comes first, so that any check of the
	// elements made before the limit would answer for it.
	@ParameterizedTest(name = "{0}")
	@CsvSource(quoteCharacter = '\'', value = {
			"broken rule, '{\"title\": \" \", \"description\": \"Description\"}'",
			"null element, 'null'"})
	void limitComesBeforeTheElements(String name, String element) {
		assertEquals("initial home content: mainHobbies: limit_reached",
				outcome(SeedHobbies.startingWith(element, "Hobby", 10)));
	}

	/** The number of main hobbies, the message of the refusal, or the whole cause chain of any other exception. */
	private String outcome(UnaryOperator<String> edit) {
		try {
			return "main hobbies: " + reader.read(SeedJson.edited(edit)).hobbies().size();
		}
		catch (HomeSeedException refused) {
			return refused.getMessage();
		}
		catch (RuntimeException other) {
			return FailureChains.causeChain(other);
		}
	}

}
