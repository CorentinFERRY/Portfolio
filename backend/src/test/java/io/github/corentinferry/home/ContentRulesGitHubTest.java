package io.github.corentinferry.home;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * R19 and R20: a GitHub link is the https URL of one profile, github.com
 * followed by a single identifier, and nothing else. A refusal is compared as
 * the pair of field and rule code, the code written in full, so that these
 * tests compile without the constants they expect.
 */
class ContentRulesGitHubTest {

	private static final String FIELD = "profile.githubUrl";

	// R19
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void acceptsGitHubProfiles(String link, String expected) {
		assertEquals(expected, accepted(link));
	}

	static Stream<Arguments> acceptsGitHubProfiles() {
		return Stream.of(
				link("mixed case identifier", "https://github.com/CorentinFERRY", "https://github.com/CorentinFERRY"),
				link("upper case host", "https://GITHUB.COM/CorentinFERRY", "https://GITHUB.COM/CorentinFERRY"),
				link("upper case scheme, one character", "HTTPS://github.com/a", "HTTPS://github.com/a"),
				link("hyphen and digit", "https://github.com/a-b1", "https://github.com/a-b1"),
				link("39 characters", "https://github.com/" + "a".repeat(39), "https://github.com/" + "a".repeat(39)),
				link("surrounding spaces stripped", " https://github.com/someone ", "https://github.com/someone"));
	}

	// R20
	@Test
	void returnsNullForAbsentLink() {
		assertNull(accepted(null));
	}

	// R20
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsGitHubLink(String link, String code) {
		assertEquals(List.of(FIELD, code), outcomeOf(link));
	}

	static Stream<Arguments> rejectsGitHubLink() {
		return Stream.of(
				refusal("http", "http://github.com/x", "not_https"),
				refusal("www host", "https://www.github.com/x", "github_host"),
				refusal("host followed by another domain", "https://github.com.evil.com/x", "github_host"),
				refusal("host ending with github.com", "https://evilgithub.com/x", "github_host"),
				refusal("subdomain", "https://gist.github.com/x", "github_host"),
				refusal("explicit port", "https://github.com:443/x", "github_host"),
				refusal("empty port", "https://github.com:/x", "github_host"),
				refusal("user info", "https://user@github.com/x", "user_info"),
				refusal("no path", "https://github.com", "github_path"),
				refusal("root path", "https://github.com/", "github_path"),
				refusal("trailing slash", "https://github.com/x/", "github_path"),
				refusal("two segments", "https://github.com/login/depot", "github_path"),
				refusal("query", "https://github.com/x?tab=repositories", "github_path"),
				refusal("empty query", "https://github.com/x?", "github_path"),
				refusal("fragment", "https://github.com/x#readme", "github_path"),
				refusal("empty fragment", "https://github.com/x#", "github_path"),
				refusal("encoded slash", "https://github.com/a%2Fb", "github_path"),
				refusal("leading hyphen", "https://github.com/-x", "github_path"),
				refusal("trailing hyphen", "https://github.com/x-", "github_path"),
				refusal("double hyphen", "https://github.com/a--b", "github_path"),
				refusal("40 characters", "https://github.com/" + "a".repeat(40), "github_path"),
				refusal("underscore", "https://github.com/a_b", "github_path"),
				refusal("accented letter", "https://github.com/café", "github_path"),
				refusal("empty", "", "blank"),
				refusal("space", "https://github.com/a b", "not_a_url"),
				refusal("opaque", "https:github.com/x", "not_a_url"),
				refusal("line feed", "https://github.com/a\nb", "line_break"),
				refusal("256 code points", "https://github.com/" + "a".repeat(237), "too_long"));
	}

	private static Arguments link(String name, String link, String expected) {
		return arguments(named(name, link), expected);
	}

	private static Arguments refusal(String name, String link, String code) {
		return arguments(named(name, link), code);
	}

	private static String accepted(String link) {
		try {
			return ContentRules.optionalGitHub(FIELD, link);
		}
		catch (RuntimeException refused) {
			return fail("expected the link to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	/** The field and rule code of the violation, or a marker when nothing was thrown. */
	private static List<Object> outcomeOf(String link) {
		try {
			ContentRules.optionalGitHub(FIELD, link);
		}
		catch (ContentRuleViolation violation) {
			return List.of(violation.field(), violation.rule().code());
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + FailureChains.causeChain(other));
		}
		return List.of("nothing thrown");
	}

}
