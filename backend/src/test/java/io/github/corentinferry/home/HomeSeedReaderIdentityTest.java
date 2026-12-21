package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static io.github.corentinferry.home.SeedJson.removing;
import static io.github.corentinferry.home.SeedJson.replacing;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * R30: the reader gives the full name and the GitHub link of the file to the
 * profile, in their places. An absent or null link is kept as null; an
 * absent or null name refuses the file, as does a link the rule refuses.
 */
class HomeSeedReaderIdentityTest {

	private static final String FULL_NAME = " \"fullName\": \"Fake full name\",";
	private static final String GITHUB_URL = " \"githubUrl\": \"https://github.com/fake-user\",";

	private final HomeSeedReader reader = new HomeSeedReader();

	@Test
	void readsNameAndGitHubLink() {
		HomeProfile profile = accepted(UnaryOperator.identity()).profile();

		assertEquals(List.of("Fake full name", "https://github.com/fake-user"),
				Arrays.asList(profile.fullName(), profile.githubUrl()));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void keepsAbsentGitHubLinkAsNull(UnaryOperator<String> edit) {
		assertNull(accepted(edit).profile().githubUrl());
	}

	static Stream<Arguments> keepsAbsentGitHubLinkAsNull() {
		return Stream.of(
				arguments(named("absent", removing(GITHUB_URL))),
				arguments(named("null", replacing(GITHUB_URL, " \"githubUrl\": null,"))));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void refusesFileWithoutFullName(UnaryOperator<String> edit) {
		assertEquals("initial home content: profile: profile.fullName: missing", outcome(edit));
	}

	static Stream<Arguments> refusesFileWithoutFullName() {
		return Stream.of(
				arguments(named("absent", removing(FULL_NAME))),
				arguments(named("null", replacing(FULL_NAME, " \"fullName\": null,"))));
	}

	@Test
	void refusesGitHubLinkByItsRule() {
		assertEquals("initial home content: profile: profile.githubUrl: github_host",
				outcome(replacing("\"https://github.com/fake-user\"", "\"https://www.github.com/fake-user\"")));
	}

	private HomeContent accepted(UnaryOperator<String> edit) {
		try {
			return reader.read(SeedJson.edited(edit));
		}
		catch (RuntimeException refused) {
			return fail("expected the content to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	/** The message of the refusal, or what happened instead. */
	private String outcome(UnaryOperator<String> edit) {
		try {
			reader.read(SeedJson.edited(edit));
		}
		catch (HomeSeedException refused) {
			return refused.getMessage();
		}
		catch (RuntimeException other) {
			return FailureChains.causeChain(other);
		}
		return "accepted";
	}

}
