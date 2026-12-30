package io.github.corentinferry.home;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R31 of slice 11d2: the limit of the main hobbies, written once and shared by
 * the initial content and the admin writes. The bounds are written out, never
 * read from the production constant.
 */
class HomeHobbiesTest {

	@ParameterizedTest(name = "{0} hobbies")
	@CsvSource({"9, true", "10, true", "11, false"})
	void fitsInTheList(int count, boolean expected) {
		assertEquals(expected, HomeHobbies.fitsInList(count));
	}

}
