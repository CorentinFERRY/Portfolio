package io.github.corentinferry.home;

import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static io.github.corentinferry.home.SeedJson.replacingRange;

/**
 * Edits of the fake content that give each bubble group a chosen number of
 * bubbles. The labels of a group are distinct, so that only their number can
 * be refused.
 */
final class SeedBubbles {

	private SeedBubbles() {
	}

	/** The five groups, in the order of the file, with labels made from one prefix. */
	static UnaryOperator<String> sized(String prefix, int quality, int language, int framework, int tool,
			int otherHobby) {
		return replacingRange("\"bubbles\": {", "\"steps\": [", "\"bubbles\": {"
				+ "\"QUALITY\": " + labels(prefix, quality)
				+ ", \"LANGUAGE\": " + labels(prefix, language)
				+ ", \"FRAMEWORK\": " + labels(prefix, framework)
				+ ", \"TOOL\": " + labels(prefix, tool)
				+ ", \"OTHER_HOBBY\": " + labels(prefix, otherHobby) + "}, ");
	}

	private static String labels(String prefix, int count) {
		return IntStream.rangeClosed(1, count).mapToObj(number -> "\"" + prefix + " " + number + "\"")
				.collect(Collectors.joining(", ", "[", "]"));
	}

}
