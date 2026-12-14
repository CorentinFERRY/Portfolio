package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R12: the stored codes are a contract with the frontend, which translates
 * them; the expected lists are written out, never read from the enums.
 */
class ProfileCodesTest {

	@Test
	void statusCodesAreTheContract() {
		assertEquals(List.of("SEEKING_APPRENTICESHIP", "SEEKING_JOB", "IN_APPRENTICESHIP", "EMPLOYED", "IN_TRAINING"),
				Arrays.stream(ProfileStatus.values()).map(Enum::name).toList());
	}

	@Test
	void availabilityCodesAreTheContract() {
		assertEquals(List.of("AVAILABLE_NOW", "AVAILABLE_LATER", "UNAVAILABLE"),
				Arrays.stream(Availability.values()).map(Enum::name).toList());
	}

}
