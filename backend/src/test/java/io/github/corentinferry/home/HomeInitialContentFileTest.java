package io.github.corentinferry.home;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.core.io.ClassPathResource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R110: the initial content shipped with the application is accepted by the
 * strict reader, and none of its lists is empty. No value is checked nor
 * shown: the texts change without touching this test.
 */
class HomeInitialContentFileTest {

	@Test
	void isAccepted() {
		initialContent();
	}

	@ParameterizedTest
	@EnumSource(BubbleGroup.class)
	void holdsBubblesInEveryGroup(BubbleGroup group) {
		HomeContent content = initialContent();

		assertTrue(content.bubbles().stream().anyMatch(bubble -> bubble.group() == group), "at least one bubble");
	}

	@Test
	void holdsSteps() {
		HomeContent content = initialContent();

		assertFalse(content.steps().isEmpty(), "no step");
	}

	@Test
	void holdsMainHobbies() {
		HomeContent content = initialContent();

		assertFalse(content.hobbies().isEmpty(), "no main hobby");
	}

	/** A refusal names a place and a rule only, never a value, so its message can be shown. */
	private static HomeContent initialContent() {
		try {
			return new HomeSeedReader().read(new ClassPathResource("home/initial-content.json"));
		}
		catch (RuntimeException refused) {
			return fail("expected the initial content to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

}
