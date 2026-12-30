package io.github.corentinferry.home;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R4 of slice 11d2: the limit of the timeline, written once and shared by the
 * initial content and the admin writes. The bounds are written out, never read
 * from the production constant.
 */
class HomeStepsTest {

	@ParameterizedTest(name = "{0} steps")
	@CsvSource({"19, true", "20, true", "21, false"})
	void fitsInTheTimeline(int count, boolean expected) {
		assertEquals(expected, HomeSteps.fitsInTimeline(count));
	}

}
