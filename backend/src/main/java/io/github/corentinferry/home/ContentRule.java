package io.github.corentinferry.home;

import java.util.Locale;

/**
 * The rules a home content value can break. Only the code of a rule is ever
 * reported, never the value that broke it.
 */
public enum ContentRule {

	MISSING,
	BLANK,
	TOO_LONG,
	LINE_BREAK,
	CARRIAGE_RETURN,
	CONTROL_CHARACTER,
	FORMAT_CHARACTER,
	LONE_SURROGATE,
	LINE_SEPARATOR,
	NOT_A_URL,
	NOT_HTTPS,
	USER_INFO,
	LINKEDIN_HOST,
	LINKEDIN_PATH,
	RELATIVE_PATH,
	EMAIL,
	OUT_OF_RANGE,
	DUPLICATE,
	END_BEFORE_START,
	GITHUB_HOST,
	GITHUB_PATH;

	public String code() {
		return name().toLowerCase(Locale.ROOT);
	}

}
