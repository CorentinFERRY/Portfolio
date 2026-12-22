package io.github.corentinferry.home;

import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static io.github.corentinferry.home.SeedJson.replacing;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R64 of slice 11d: the initial content follows the limit of 20 bubbles, group
 * by group. The numbers are written out, never read from the production
 * constant.
 */
class HomeSeedReaderLimitTest {

	private final HomeSeedReader reader = new HomeSeedReader();

	// 100 bubbles in all: a limit counted over every group would refuse them.
	@Test
	void acceptsTwentyInEveryGroup() {
		assertEquals("QUALITY 20, LANGUAGE 20, FRAMEWORK 20, TOOL 20, OTHER_HOBBY 20",
				outcome(SeedBubbles.sized("Label", 20, 20, 20, 20, 20)));
	}

	// The other groups are full, so that the message must name the right one.
	@ParameterizedTest(name = "{5}")
	@CsvSource({
			"21, 20, 20, 20, 20, initial home content: bubbles.QUALITY: limit_reached",
			"20, 21, 20, 20, 20, initial home content: bubbles.LANGUAGE: limit_reached",
			"20, 20, 21, 20, 20, initial home content: bubbles.FRAMEWORK: limit_reached",
			"20, 20, 20, 21, 20, initial home content: bubbles.TOOL: limit_reached",
			"20, 20, 20, 20, 21, initial home content: bubbles.OTHER_HOBBY: limit_reached"})
	void refusesTwentyOneInAGroup(int quality, int language, int framework, int tool, int otherHobby,
			String expected) {
		assertEquals(expected, outcome(SeedBubbles.sized("Label", quality, language, framework, tool, otherHobby)));
	}

	// The size of a group is read after its presence is checked, never on null.
	@Test
	void refusesANullGroup() {
		assertEquals("initial home content: bubbles.TOOL: missing",
				outcome(replacing("[\"Fake tool A\", \"Fake tool B\", \"Fake tool C\"]", "null")));
	}

	/**
	 * The number of bubbles of each group, the message of the refusal, or the
	 * whole cause chain of any other exception.
	 */
	private String outcome(UnaryOperator<String> edit) {
		try {
			HomeContent content = reader.read(SeedJson.edited(edit));
			return Stream.of(BubbleGroup.values())
					.map(group -> group + " "
							+ content.bubbles().stream().filter(bubble -> bubble.group() == group).count())
					.collect(Collectors.joining(", "));
		}
		catch (HomeSeedException refused) {
			return refused.getMessage();
		}
		catch (RuntimeException other) {
			return FailureChains.causeChain(other);
		}
	}

}
