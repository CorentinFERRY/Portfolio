package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R31: the stored codes are a contract with the frontend, which translates
 * them; the expected list is written out, never read from the enum.
 */
class BubbleGroupTest {

	@Test
	void groupCodesAreTheContract() {
		assertEquals(List.of("QUALITY", "LANGUAGE", "FRAMEWORK", "TOOL", "OTHER_HOBBY"),
				Arrays.stream(BubbleGroup.values()).map(Enum::name).toList());
	}

}
