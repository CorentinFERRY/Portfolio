package io.github.corentinferry.home;

import java.net.URI;
import java.net.URISyntaxException;
import java.text.Normalizer;

/**
 * Normalizes and checks the texts, links and e-mail of the home content, so
 * that every caller stores the same form and an invalid value is refused
 * before it reaches the database.
 *
 * <p>Order: CRLF becomes LF; every code point is checked before the edges
 * are stripped, so that a forbidden character at an edge is refused rather
 * than silently removed; then NFC, stripping, blank check and length in code
 * points, the unit of a database character. Link and e-mail rules come last.
 * A violation names the field and the rule only, never the value.
 */
public final class ContentRules {

	private static final int MAX_LINK = 255;
	private static final int MAX_EMAIL = 254;
	private static final int MAX_EMAIL_LOCAL_PART = 64;
	private static final String LINKEDIN_PROFILE_PATH = "/in/";
	private static final String GITHUB_AUTHORITY = "github.com";
	private static final int MAX_GITHUB_IDENTIFIER = 39;

	private ContentRules() {
	}

	/** A required value on one line, at most {@code maxCodePoints} code points. */
	public static String requiredLine(String field, String value, int maxCodePoints) {
		return text(field, required(field, value), maxCodePoints, false);
	}

	/** Like {@link #requiredLine}, but {@code null} means absent and is returned as is. */
	public static String optionalLine(String field, String value, int maxCodePoints) {
		return value == null ? null : text(field, value, maxCodePoints, false);
	}

	/** A required value where line feeds are allowed, at most {@code maxCodePoints} code points. */
	public static String requiredText(String field, String value, int maxCodePoints) {
		return text(field, required(field, value), maxCodePoints, true);
	}

	/** Like {@link #requiredText}, but {@code null} means absent and is returned as is. */
	public static String optionalText(String field, String value, int maxCodePoints) {
		return value == null ? null : text(field, value, maxCodePoints, true);
	}

	/**
	 * A required e-mail address, at most 254 code points. Simple rules rather
	 * than the full RFC: the frontend builds a {@code mailto:} link from it, so
	 * characters such as {@code ?}, {@code &} or {@code ,} must never pass.
	 */
	public static String email(String field, String value) {
		String email = text(field, required(field, value), MAX_EMAIL, false);
		int at = email.indexOf('@');
		if (at < 0 || at != email.lastIndexOf('@')
				|| !isLocalPart(email.substring(0, at)) || !isDomain(email.substring(at + 1))) {
			throw violation(field, ContentRule.EMAIL);
		}
		return email;
	}

	/** An optional https link to a LinkedIn profile, at most 255 code points. */
	public static String optionalLinkedIn(String field, String value) {
		if (value == null) {
			return null;
		}
		String link = text(field, value, MAX_LINK, false);
		URI uri = httpsUri(field, link);
		String host = uri.getHost();
		if (!(host.equalsIgnoreCase("linkedin.com") || host.equalsIgnoreCase("www.linkedin.com"))
				|| uri.getPort() != -1) {
			throw violation(field, ContentRule.LINKEDIN_HOST);
		}
		String path = uri.getRawPath();
		if (path == null || !path.startsWith(LINKEDIN_PROFILE_PATH) || path.length() == LINKEDIN_PROFILE_PATH.length()) {
			throw violation(field, ContentRule.LINKEDIN_PATH);
		}
		return link;
	}

	/**
	 * An optional https link to one GitHub profile, at most 255 code points:
	 * the authority is exactly github.com, then one identifier as GitHub
	 * allows it, without query or fragment. The authority is compared whole,
	 * since an empty port ({@code github.com:}) leaves {@code getPort()} at -1.
	 */
	public static String optionalGitHub(String field, String value) {
		if (value == null) {
			return null;
		}
		String link = text(field, value, MAX_LINK, false);
		URI uri = httpsUri(field, link);
		if (!GITHUB_AUTHORITY.equalsIgnoreCase(uri.getRawAuthority())) {
			throw violation(field, ContentRule.GITHUB_HOST);
		}
		if (uri.getRawQuery() != null || uri.getRawFragment() != null || !isGitHubProfilePath(uri.getRawPath())) {
			throw violation(field, ContentRule.GITHUB_PATH);
		}
		return link;
	}

	/**
	 * An optional link to the CV: a root-relative path to a static file, or an
	 * https URL, at most 255 code points. The path allows a short list of ASCII
	 * characters only, so that no encoding, query or parent segment can slip
	 * through, and never {@code //}, which a browser reads as another host.
	 */
	public static String optionalCvLink(String field, String value) {
		if (value == null) {
			return null;
		}
		String link = text(field, value, MAX_LINK, false);
		if (link.startsWith("/")) {
			if (link.contains("//") || link.contains("..") || !link.chars().allMatch(ContentRules::isPathCharacter)) {
				throw violation(field, ContentRule.RELATIVE_PATH);
			}
			return link;
		}
		httpsUri(field, link);
		return link;
	}

	/** Any required value, such as a code of an enum: {@code null} is refused as {@code missing}. */
	public static <T> T required(String field, T value) {
		if (value == null) {
			throw violation(field, ContentRule.MISSING);
		}
		return value;
	}

	/**
	 * The place of an element in its list: zero or more. Gaps and equal
	 * positions are accepted; the id decides between equal positions.
	 */
	public static int position(String field, int position) {
		if (position < 0) {
			throw violation(field, ContentRule.OUT_OF_RANGE);
		}
		return position;
	}

	private static String text(String field, String value, int maxCodePoints, boolean multiline) {
		String unified = value.replace("\r\n", "\n");
		unified.codePoints().forEach(codePoint -> checkCharacter(field, codePoint, multiline));
		String stripped = stripEdges(Normalizer.normalize(unified, Normalizer.Form.NFC));
		if (stripped.isEmpty()) {
			throw violation(field, ContentRule.BLANK);
		}
		if (stripped.codePointCount(0, stripped.length()) > maxCodePoints) {
			throw violation(field, ContentRule.TOO_LONG);
		}
		return stripped;
	}

	private static void checkCharacter(String field, int codePoint, boolean multiline) {
		if (codePoint == '\n') {
			if (!multiline) {
				throw violation(field, ContentRule.LINE_BREAK);
			}
			return;
		}
		if (codePoint == '\r') {
			throw violation(field, ContentRule.CARRIAGE_RETURN);
		}
		int type = Character.getType(codePoint);
		if (type == Character.CONTROL) {
			throw violation(field, ContentRule.CONTROL_CHARACTER);
		}
		if (type == Character.FORMAT) {
			throw violation(field, ContentRule.FORMAT_CHARACTER);
		}
		if (type == Character.SURROGATE) {
			throw violation(field, ContentRule.LONE_SURROGATE);
		}
		if (type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR) {
			throw violation(field, ContentRule.LINE_SEPARATOR);
		}
	}

	/**
	 * Strips what String.strip() strips, and also the Zs separators it keeps,
	 * such as U+00A0, U+2007 and U+202F.
	 */
	private static String stripEdges(String value) {
		int start = 0;
		int end = value.length();
		while (start < end && isEdgeSpace(value.codePointAt(start))) {
			start += Character.charCount(value.codePointAt(start));
		}
		while (end > start && isEdgeSpace(value.codePointBefore(end))) {
			end -= Character.charCount(value.codePointBefore(end));
		}
		return value.substring(start, end);
	}

	private static boolean isEdgeSpace(int codePoint) {
		return Character.isWhitespace(codePoint) || Character.getType(codePoint) == Character.SPACE_SEPARATOR;
	}

	/** The parser's exception is dropped, never chained: its message may quote the value. */
	private static URI httpsUri(String field, String link) {
		URI uri;
		try {
			uri = new URI(link);
		}
		catch (URISyntaxException unparsable) {
			throw violation(field, ContentRule.NOT_A_URL);
		}
		if (!"https".equalsIgnoreCase(uri.getScheme())) {
			throw violation(field, ContentRule.NOT_HTTPS);
		}
		if (uri.getHost() == null) {
			throw violation(field, ContentRule.NOT_A_URL);
		}
		if (uri.getRawUserInfo() != null) {
			throw violation(field, ContentRule.USER_INFO);
		}
		return uri;
	}

	private static boolean isLocalPart(String localPart) {
		return !localPart.isEmpty() && localPart.length() <= MAX_EMAIL_LOCAL_PART
				&& localPart.chars().allMatch(character -> isAsciiLetterOrDigit(character) || "._+-".indexOf(character) >= 0)
				&& !localPart.startsWith(".") && !localPart.endsWith(".") && !localPart.contains("..");
	}

	private static boolean isDomain(String domain) {
		if (!domain.contains(".")
				|| !domain.chars().allMatch(character -> isAsciiLetterOrDigit(character) || character == '.' || character == '-')) {
			return false;
		}
		for (String label : domain.split("\\.", -1)) {
			if (label.isEmpty() || label.startsWith("-") || label.endsWith("-")) {
				return false;
			}
		}
		return true;
	}

	/** A single identifier: ASCII letters, digits and single hyphens, none at an edge, at most 39. */
	private static boolean isGitHubProfilePath(String path) {
		if (!path.startsWith("/")) {
			return false;
		}
		String identifier = path.substring(1);
		return !identifier.isEmpty() && identifier.length() <= MAX_GITHUB_IDENTIFIER
				&& identifier.chars().allMatch(character -> isAsciiLetterOrDigit(character) || character == '-')
				&& !identifier.startsWith("-") && !identifier.endsWith("-") && !identifier.contains("--");
	}

	private static boolean isPathCharacter(int character) {
		return isAsciiLetterOrDigit(character) || "._~/-".indexOf(character) >= 0;
	}

	private static boolean isAsciiLetterOrDigit(int character) {
		return (character >= 'a' && character <= 'z') || (character >= 'A' && character <= 'Z')
				|| (character >= '0' && character <= '9');
	}

	private static ContentRuleViolation violation(String field, ContentRule rule) {
		return new ContentRuleViolation(field, rule);
	}

}
