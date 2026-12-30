package io.github.corentinferry.home;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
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
 * Rules of group 0 of slice 11b (R1 to R10). Every case has an ASCII name,
 * so that no control character reaches a report.
 */
class ContentRulesTest {

	private static final String FIELD = "profile.location";
	private static final int MAX = 80;

	private static final UnaryOperator<String> REQUIRED_LINE = value -> ContentRules.requiredLine(FIELD, value, MAX);
	private static final UnaryOperator<String> OPTIONAL_LINE = value -> ContentRules.optionalLine(FIELD, value, MAX);
	private static final UnaryOperator<String> REQUIRED_TEXT = value -> ContentRules.requiredText(FIELD, value, MAX);
	private static final UnaryOperator<String> OPTIONAL_TEXT = value -> ContentRules.optionalText(FIELD, value, MAX);
	private static final UnaryOperator<String> EMAIL = value -> ContentRules.email(FIELD, value);
	private static final UnaryOperator<String> LINKEDIN = value -> ContentRules.optionalLinkedIn(FIELD, value);
	private static final UnaryOperator<String> CV_LINK = value -> ContentRules.optionalCvLink(FIELD, value);

	private static final String GRINNING_FACE = "😀";
	private static final String LINKEDIN_PREFIX = "https://www.linkedin.com/in/";

	// R1: normalized value

	@Test
	void stripsSurroundingWhitespace() {
		assertEquals("Lyon", REQUIRED_LINE.apply("  Lyon  "));
	}

	@Test
	void stripsSurroundingWhitespaceAndLineFeedsOfText() {
		assertEquals("Texte", REQUIRED_TEXT.apply("\n Texte \n"));
	}

	// U+00A0, U+2007 and U+202F are Zs but not Character.isWhitespace, so
	// String.strip() alone keeps them; U+3000 is removed by both.
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void stripsSpaceSeparatorsAtTheEdges(String edge) {
		assertEquals("Lyon", REQUIRED_LINE.apply(edge + "Lyon" + edge));
	}

	static Stream<Named<String>> stripsSpaceSeparatorsAtTheEdges() {
		return Stream.of(
				named("U+00A0 no-break space", " "),
				named("U+2007 figure space", " "),
				named("U+202F narrow no-break space", " "),
				named("U+3000 ideographic space", "　"));
	}

	@Test
	void keepsNoBreakSpaceInsideTheValue() {
		assertEquals("Saint Malo", REQUIRED_LINE.apply("Saint Malo"));
	}

	@Test
	void composesToNfc() {
		assertEquals("été", REQUIRED_LINE.apply("été"));
	}

	@Test
	void convertsCrlfToLf() {
		assertEquals("a\nb", REQUIRED_TEXT.apply("a\r\nb"));
	}

	// R2: required, blank and absent values

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsMissingRequiredValue(UnaryOperator<String> rule) {
		assertRejected(ContentRule.MISSING, rule, null);
	}

	static Stream<Named<UnaryOperator<String>>> rejectsMissingRequiredValue() {
		return Stream.of(
				named("required line", REQUIRED_LINE),
				named("required text", REQUIRED_TEXT),
				named("email", EMAIL));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsBlankValue(UnaryOperator<String> rule, String value) {
		assertRejected(ContentRule.BLANK, rule, value);
	}

	static Stream<Arguments> rejectsBlankValue() {
		return Stream.of(
				arguments(named("required line, empty", REQUIRED_LINE), ""),
				arguments(named("required line, spaces", REQUIRED_LINE), "   "),
				arguments(named("required line, Zs only", REQUIRED_LINE), "   "),
				arguments(named("optional line, empty", OPTIONAL_LINE), ""),
				arguments(named("required text, line feeds", REQUIRED_TEXT), "\n\n"),
				arguments(named("optional text, empty", OPTIONAL_TEXT), ""),
				arguments(named("email, empty", EMAIL), ""),
				arguments(named("linkedin, empty", LINKEDIN), ""),
				arguments(named("cv link, empty", CV_LINK), ""));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void returnsNullForAbsentOptionalValue(UnaryOperator<String> rule) {
		assertNull(rule.apply(null));
	}

	static Stream<Named<UnaryOperator<String>>> returnsNullForAbsentOptionalValue() {
		return Stream.of(
				named("optional line", OPTIONAL_LINE),
				named("optional text", OPTIONAL_TEXT),
				named("linkedin", LINKEDIN),
				named("cv link", CV_LINK));
	}

	// R3: length in code points, maximum included, after normalization

	@Test
	void acceptsExactlyMaxCodePointsOnALine() {
		String fiveFaces = GRINNING_FACE.repeat(5);

		assertEquals(fiveFaces, ContentRules.requiredLine(FIELD, fiveFaces, 5));
	}

	@Test
	void acceptsExactlyMaxCodePointsInAText() {
		String fiveFaces = GRINNING_FACE.repeat(5);

		assertEquals(fiveFaces, ContentRules.requiredText(FIELD, fiveFaces, 5));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsOneCodePointOverMax(String value) {
		assertRejected(ContentRule.TOO_LONG, candidate -> ContentRules.requiredLine(FIELD, candidate, 5), value);
	}

	static Stream<Named<String>> rejectsOneCodePointOverMax() {
		return Stream.of(
				named("six faces", GRINNING_FACE.repeat(6)),
				named("six letters", "abcdef"));
	}

	@Test
	void countsLengthAfterNfc() {
		assertEquals("é", ContentRules.requiredLine(FIELD, "é", 1));
	}

	@Test
	void countsLengthAfterStripping() {
		assertEquals("a", ContentRules.requiredLine(FIELD, " a ", 1));
	}

	// R4: line breaks

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsLineBreakInSingleLine(UnaryOperator<String> rule, String value) {
		assertRejected(ContentRule.LINE_BREAK, rule, value);
	}

	static Stream<Arguments> rejectsLineBreakInSingleLine() {
		return Stream.of(
				arguments(named("required line, LF", REQUIRED_LINE), "a\nb"),
				arguments(named("required line, CRLF", REQUIRED_LINE), "a\r\nb"),
				arguments(named("required line, LF at the end", REQUIRED_LINE), "a\n"),
				arguments(named("optional line, LF", OPTIONAL_LINE), "a\nb"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void keepsLineBreakInText(UnaryOperator<String> rule) {
		assertEquals("a\nb", rule.apply("a\nb"));
	}

	static Stream<Named<UnaryOperator<String>>> keepsLineBreakInText() {
		return Stream.of(
				named("required text", REQUIRED_TEXT),
				named("optional text", OPTIONAL_TEXT));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsLoneCarriageReturn(UnaryOperator<String> rule, String value) {
		assertRejected(ContentRule.CARRIAGE_RETURN, rule, value);
	}

	static Stream<Arguments> rejectsLoneCarriageReturn() {
		return Stream.of(
				arguments(named("line, CR inside", REQUIRED_LINE), "a\rb"),
				arguments(named("line, CR at the end", REQUIRED_LINE), "a\r"),
				arguments(named("text, CR inside", REQUIRED_TEXT), "a\rb"),
				arguments(named("text, LF then CR", REQUIRED_TEXT), "a\n\rb"));
	}

	// R5: forbidden characters

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsControlCharacters(UnaryOperator<String> rule, String character) {
		assertRejected(ContentRule.CONTROL_CHARACTER, rule, "a" + character + "b");
	}

	static Stream<Arguments> rejectsControlCharacters() {
		return inLineAndText(
				named("U+0000", "\u0000"),
				named("U+0009 tab", "\t"),
				named("U+001B escape", "\u001B"),
				named("U+007F delete", "\u007F"),
				named("U+0085 next line", "\u0085"));
	}

	// Checked before stripping: a tab or U+001F at an edge is refused, not removed.
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsControlCharacterAtTheEdges(String value) {
		assertRejected(ContentRule.CONTROL_CHARACTER, REQUIRED_LINE, value);
	}

	static Stream<Named<String>> rejectsControlCharacterAtTheEdges() {
		return Stream.of(
				named("leading tab", "\tLyon"),
				named("trailing U+001F", "Lyon\u001F"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsFormatCharacters(UnaryOperator<String> rule, String character) {
		assertRejected(ContentRule.FORMAT_CHARACTER, rule, "a" + character + "b");
	}

	static Stream<Arguments> rejectsFormatCharacters() {
		return inLineAndText(
				named("U+00AD soft hyphen", "­"),
				named("U+200B zero width space", "​"),
				named("U+200D zero width joiner", "‍"),
				named("U+202E right-to-left override", "‮"),
				named("U+2066 left-to-right isolate", "⁦"),
				named("U+FEFF byte order mark", "﻿"));
	}

	// Limit of R5: an emoji built with a zero width joiner is refused.
	@Test
	void rejectsEmojiJoinedByZwj() {
		assertRejected(ContentRule.FORMAT_CHARACTER, REQUIRED_LINE, "👩‍💻");
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsLoneSurrogates(UnaryOperator<String> rule, String value) {
		assertRejected(ContentRule.LONE_SURROGATE, rule, value);
	}

	static Stream<Arguments> rejectsLoneSurrogates() {
		return inLineAndText(
				named("high surrogate inside", "a\uD800b"),
				named("low surrogate inside", "a\uDC00b"),
				named("high surrogate at the end", "a\uD83D"),
				named("low surrogate at the start", "\uDE00a"));
	}

	// U+2028 and U+2029 are whitespace for strip(): refused before stripping, at the edges too.
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsLineAndParagraphSeparators(UnaryOperator<String> rule, String value) {
		assertRejected(ContentRule.LINE_SEPARATOR, rule, value);
	}

	static Stream<Arguments> rejectsLineAndParagraphSeparators() {
		return inLineAndText(
				named("U+2028 inside", "a b"),
				named("U+2029 inside", "a b"),
				named("U+2028 at the end", "a "),
				named("U+2029 at the start", " a"));
	}

	// R6: https URLs

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsUnparsableUrl(UnaryOperator<String> rule, String value) {
		assertRejected(ContentRule.NOT_A_URL, rule, value);
	}

	static Stream<Arguments> rejectsUnparsableUrl() {
		return Stream.of(
				arguments(named("linkedin, space in the path", LINKEDIN), LINKEDIN_PREFIX + "a b"),
				arguments(named("linkedin, pipe in the path", LINKEDIN), LINKEDIN_PREFIX + "a|b"),
				arguments(named("linkedin, no host", LINKEDIN), "https:///in/example"),
				arguments(named("linkedin, opaque", LINKEDIN), "https:www.linkedin.com/in/example"),
				arguments(named("cv link, space in the host", CV_LINK), "https://exa mple.com/cv.pdf"),
				arguments(named("cv link, no host", CV_LINK), "https:///cv.pdf"),
				arguments(named("cv link, opaque", CV_LINK), "https:cv.pdf"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsNonHttpsUrl(UnaryOperator<String> rule, String value) {
		assertRejected(ContentRule.NOT_HTTPS, rule, value);
	}

	static Stream<Arguments> rejectsNonHttpsUrl() {
		return Stream.of(
				arguments(named("linkedin, http", LINKEDIN), "http://www.linkedin.com/in/example"),
				arguments(named("linkedin, javascript", LINKEDIN), "javascript:alert(1)"),
				arguments(named("linkedin, ftp", LINKEDIN), "ftp://www.linkedin.com/in/example"),
				arguments(named("linkedin, scheme-relative", LINKEDIN), "//www.linkedin.com/in/example"),
				arguments(named("linkedin, no scheme", LINKEDIN), "www.linkedin.com/in/example"),
				arguments(named("cv link, http", CV_LINK), "http://example.com/cv.pdf"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsUserInfo(UnaryOperator<String> rule, String value) {
		assertRejected(ContentRule.USER_INFO, rule, value);
	}

	static Stream<Arguments> rejectsUserInfo() {
		return Stream.of(
				arguments(named("linkedin host as user info", LINKEDIN), "https://www.linkedin.com@evil.example/in/example"),
				arguments(named("linkedin, user", LINKEDIN), "https://user@www.linkedin.com/in/example"),
				arguments(named("cv link, user and password", CV_LINK), "https://user:secret@example.com/cv.pdf"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void acceptsUpperCaseSchemeAndHost(UnaryOperator<String> rule, String value) {
		assertEquals(value, rule.apply(value));
	}

	static Stream<Arguments> acceptsUpperCaseSchemeAndHost() {
		return Stream.of(
				arguments(named("linkedin", LINKEDIN), "HTTPS://WWW.LINKEDIN.COM/in/x"),
				arguments(named("cv link", CV_LINK), "HTTPS://EXAMPLE.COM/cv.pdf"));
	}

	// R7: LinkedIn host and path

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void acceptsLinkedInProfiles(String value) {
		assertEquals(value, LINKEDIN.apply(value));
	}

	static Stream<Named<String>> acceptsLinkedInProfiles() {
		return Stream.of(
				named("www host", LINKEDIN_PREFIX + "example"),
				named("bare host", "https://linkedin.com/in/example"),
				named("trailing slash", LINKEDIN_PREFIX + "example/"),
				named("255 code points", LINKEDIN_PREFIX + "a".repeat(227)));
	}

	@Test
	void rejectsLinkedInOver255CodePoints() {
		assertRejected(ContentRule.TOO_LONG, LINKEDIN, LINKEDIN_PREFIX + "a".repeat(228));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsOtherLinkedInHosts(String value) {
		assertRejected(ContentRule.LINKEDIN_HOST, LINKEDIN, value);
	}

	static Stream<Named<String>> rejectsOtherLinkedInHosts() {
		return Stream.of(
				named("country subdomain", "https://fr.linkedin.com/in/example"),
				named("longer host", "https://www.linkedin.com.evil.example/in/example"),
				named("other host, linkedin in the fragment", "https://evil.example/in/example#@www.linkedin.com"),
				named("other host, linkedin in the query", "https://evil.example/in/example?@www.linkedin.com"),
				named("explicit port 8443", "https://www.linkedin.com:8443/in/example"),
				named("explicit port 443", "https://www.linkedin.com:443/in/example"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsOtherLinkedInPaths(String value) {
		assertRejected(ContentRule.LINKEDIN_PATH, LINKEDIN, value);
	}

	static Stream<Named<String>> rejectsOtherLinkedInPaths() {
		return Stream.of(
				named("company page", "https://www.linkedin.com/company/example"),
				named("empty handle", LINKEDIN_PREFIX),
				named("no trailing slash after in", "https://www.linkedin.com/in"),
				named("root", "https://www.linkedin.com/"),
				named("no path", "https://www.linkedin.com"),
				named("upper case IN", "https://www.linkedin.com/IN/x"));
	}

	// R8: CV link

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void acceptsCvLinks(String value) {
		assertEquals(value, CV_LINK.apply(value));
	}

	static Stream<Named<String>> acceptsCvLinks() {
		return Stream.of(
				named("file at the root", "/cv.pdf"),
				named("file in a folder", "/files/cv-2026_v1.pdf"),
				named("tilde", "/~a/cv.pdf"),
				named("255 code points", "/" + "a".repeat(254)),
				named("https URL", "https://example.com/cv.pdf"));
	}

	@Test
	void rejectsCvLinkOver255CodePoints() {
		assertRejected(ContentRule.TOO_LONG, CV_LINK, "/" + "a".repeat(255));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsUnsafeRelativePaths(String value) {
		assertRejected(ContentRule.RELATIVE_PATH, CV_LINK, value);
	}

	static Stream<Named<String>> rejectsUnsafeRelativePaths() {
		return Stream.of(
				named("scheme-relative", "//evil.example/cv.pdf"),
				named("double slash inside", "/files//cv.pdf"),
				named("parent at the root", "/../cv.pdf"),
				named("parent in a folder", "/files/../cv.pdf"),
				named("two dots in a name", "/cv..pdf"),
				named("backslash", "/files\\cv.pdf"),
				named("space", "/c v.pdf"),
				named("query", "/cv.pdf?x=1"),
				named("fragment", "/cv.pdf#top"),
				named("percent", "/cv%2Epdf"),
				named("colon", "/cv:pdf"),
				named("non ASCII letter", "/cvé.pdf"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsCvLinkWithoutSlashOrHttps(String value) {
		assertRejected(ContentRule.NOT_HTTPS, CV_LINK, value);
	}

	static Stream<Named<String>> rejectsCvLinkWithoutSlashOrHttps() {
		return Stream.of(
				named("bare file name", "cv.pdf"),
				named("dot slash", "./cv.pdf"),
				named("javascript", "javascript:alert(1)"));
	}

	// R9: e-mail

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void acceptsSimpleEmails(String value) {
		assertEquals(value, EMAIL.apply(value));
	}

	static Stream<Named<String>> acceptsSimpleEmails() {
		return Stream.of(
				named("dotted local part", "prenom.nom@example.com"),
				named("plus tag and subdomain", "a+tag@sub.example.fr"),
				named("upper case, underscore and hyphen", "A_b-c@Example.com"),
				named("64 code points local part", "a".repeat(64) + "@example.com"),
				named("254 code points", "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "."
						+ "d".repeat(58) + ".fr"));
	}

	@Test
	void rejectsEmailOver254CodePoints() {
		assertRejected(ContentRule.TOO_LONG, EMAIL, "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "."
				+ "d".repeat(59) + ".fr");
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource
	void rejectsMalformedEmails(String value) {
		assertRejected(ContentRule.EMAIL, EMAIL, value);
	}

	static Stream<Named<String>> rejectsMalformedEmails() {
		return Stream.of(
				named("no at sign", "no-at.example.com"),
				named("two at signs together", "a@@example.com"),
				named("two at signs apart", "a@b@example.com"),
				named("empty local part", "@example.com"),
				named("empty domain", "a@"),
				named("domain without a dot", "a@example"),
				named("domain starting with a dot", "a@.example.com"),
				named("domain ending with a dot", "a@example.com."),
				named("two dots in the domain", "a@example..com"),
				named("local part starting with a dot", ".a@example.com"),
				named("local part ending with a dot", "a.@example.com"),
				named("two dots in the local part", "a..b@example.com"),
				named("65 code points local part", "a".repeat(65) + "@example.com"),
				named("space", "a b@example.com"),
				named("question mark", "a?cc=x@example.com"),
				named("comma", "a,b@example.com"),
				named("semicolon", "a;b@example.com"),
				named("angle brackets", "<a@example.com>"),
				named("double quotes", "\"a\"@example.com"),
				named("ampersand", "a&b@example.com"),
				named("non ASCII local part", "é@example.com"),
				named("non ASCII domain", "a@exämple.com"),
				named("underscore in the domain", "a@exa_mple.com"),
				named("label starting with a hyphen", "a@-example.com"),
				named("label ending with a hyphen", "a@example-.com"));
	}

	// R10: what a violation says

	@Test
	void violationNamesFieldAndRule() {
		ContentRuleViolation violation = new ContentRuleViolation("profile.location", ContentRule.TOO_LONG);

		assertEquals("profile.location: too_long", violation.getMessage(), "message");
		assertEquals("profile.location", violation.field(), "field");
		assertEquals(ContentRule.TOO_LONG, violation.rule(), "rule");
	}

	// The codes become an API contract in slice 11d: written out, never derived from name().
	@Test
	void ruleCodesAreTheContract() {
		List<String> codes = Stream.of(ContentRule.values()).map(ContentRule::code).toList();

		assertEquals(List.of(
				"missing",
				"blank",
				"too_long",
				"line_break",
				"carriage_return",
				"control_character",
				"format_character",
				"lone_surrogate",
				"line_separator",
				"not_a_url",
				"not_https",
				"user_info",
				"linkedin_host",
				"linkedin_path",
				"relative_path",
				"email",
				"out_of_range",
				"duplicate",
				"end_before_start",
				"github_host",
				"github_path"), codes);
	}

	private static Stream<Arguments> inLineAndText(Named<?>... values) {
		return Stream.of(values).flatMap(value -> Stream.of(
				arguments(named("line, " + value.getName(), REQUIRED_LINE), value.getPayload()),
				arguments(named("text, " + value.getName(), REQUIRED_TEXT), value.getPayload())));
	}

	private static void assertRejected(ContentRule expected, UnaryOperator<String> rule, String value) {
		ContentRuleViolation violation = violationOf(rule, value);
		assertEquals(expected, violation.rule(), "rule");
		assertEquals(FIELD, violation.field(), "field");
	}

	private static ContentRuleViolation violationOf(UnaryOperator<String> rule, String value) {
		try {
			rule.apply(value);
		}
		catch (ContentRuleViolation violation) {
			return violation;
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + causeChain(other), other);
		}
		return fail("expected a ContentRuleViolation, nothing was thrown");
	}

	private static String causeChain(Throwable throwable) {
		StringBuilder chain = new StringBuilder();
		for (Throwable current = throwable; current != null; current = current.getCause()) {
			if (!chain.isEmpty()) {
				chain.append(" <- ");
			}
			chain.append(current);
		}
		return chain.toString();
	}

}
