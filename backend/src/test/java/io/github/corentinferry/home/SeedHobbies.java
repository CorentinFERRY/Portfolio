package io.github.corentinferry.home;

import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static io.github.corentinferry.home.SeedJson.replacingRange;

/**
 * Edits of the fake content that give it a chosen number of main hobbies. The
 * numbered hobbies are valid, so that only their number can be refused.
 */
final class SeedHobbies {

	private SeedHobbies() {
	}

	/** Valid hobbies only, with titles made from one prefix. */
	static UnaryOperator<String> sized(String prefix, int count) {
		return replacingHobbies(valid(prefix, count));
	}

	/** One element written as it is in the file, then valid hobbies: one more than their number in all. */
	static UnaryOperator<String> startingWith(String element, String prefix, int count) {
		return replacingHobbies(Stream.concat(Stream.of(element), valid(prefix, count)));
	}

	private static Stream<String> valid(String prefix, int count) {
		return IntStream.rangeClosed(1, count).mapToObj(number -> "{\"title\": \"" + prefix + " " + number
				+ "\", \"description\": \"Description\"}");
	}

	/** The main hobbies are the last section, so the replaced range stops at the end of the file. */
	private static UnaryOperator<String> replacingHobbies(Stream<String> elements) {
		return replacingRange("\"mainHobbies\": [", "]\n}",
				elements.collect(Collectors.joining(", ", "\"mainHobbies\": [", "")));
	}

}
