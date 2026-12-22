package io.github.corentinferry.home;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * R62 and R63 of slice 11d: the two rules of a bubble group, each written once
 * and shared by the initial content and the admin writes. The bounds are
 * written out, never read from the production constant.
 */
class HomeBubblesGroupTest {

	// R62
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void tellsADuplicate(List<HomeBubble> bubbles, boolean expected) {
		assertEquals(expected, HomeBubbles.holdsDuplicate(bubbles));
	}

	static Stream<Arguments> tellsADuplicate() {
		return Stream.of(
				arguments(named("same group, other case",
						List.of(bubble(BubbleGroup.TOOL, "Git"), bubble(BubbleGroup.TOOL, "GIT"))), true),
				arguments(named("same label in two groups",
						List.of(bubble(BubbleGroup.TOOL, "Git"), bubble(BubbleGroup.LANGUAGE, "Git"))), false),
				arguments(named("distinct labels in one group",
						List.of(bubble(BubbleGroup.TOOL, "Git"), bubble(BubbleGroup.TOOL, "Maven"))), false));
	}

	// R63
	@ParameterizedTest(name = "{0} bubbles")
	@CsvSource({"19, true", "20, true", "21, false"})
	void fitsInAGroup(int count, boolean expected) {
		assertEquals(expected, HomeBubbles.fitsInGroup(count));
	}

	private static HomeBubble bubble(BubbleGroup group, String label) {
		return new HomeBubble(group, label, 0);
	}

}
