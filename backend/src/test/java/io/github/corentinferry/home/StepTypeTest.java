package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R53: the stored codes are a contract with the frontend, which translates
 * them; the expected list is written out, never read from the enum.
 */
class StepTypeTest {

	@Test
	void typeCodesAreTheContract() {
		assertEquals(List.of("EDUCATION", "EXPERIENCE"), Arrays.stream(StepType.values()).map(Enum::name).toList());
	}

}
