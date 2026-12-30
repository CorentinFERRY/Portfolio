package io.github.corentinferry.home;

import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static io.github.corentinferry.home.SeedJson.replacingRange;

/**
 * Edits of the fake content that give the timeline a chosen number of steps.
 * The numbered steps are valid, so that only their number can be refused.
 */
final class SeedSteps {

	private SeedSteps() {
	}

	/** Valid steps only, with titles made from one prefix. */
	static UnaryOperator<String> sized(String prefix, int count) {
		return replacingSteps(valid(prefix, count));
	}

	/** One element written as it is in the file, then valid steps: one more than their number in all. */
	static UnaryOperator<String> startingWith(String element, String prefix, int count) {
		return replacingSteps(Stream.concat(Stream.of(element), valid(prefix, count)));
	}

	private static Stream<String> valid(String prefix, int count) {
		return IntStream.rangeClosed(1, count).mapToObj(number -> "{\"type\": \"EDUCATION\", \"title\": \"" + prefix
				+ " " + number + "\", \"startYear\": 2001}");
	}

	private static UnaryOperator<String> replacingSteps(Stream<String> elements) {
		return replacingRange("\"steps\": [", "\"mainHobbies\": [",
				elements.collect(Collectors.joining(", ", "\"steps\": [", "], ")));
	}

}
