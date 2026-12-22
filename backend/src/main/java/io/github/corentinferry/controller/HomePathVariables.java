package io.github.corentinferry.controller;

import java.util.regex.Pattern;

/**
 * Reads the path variables of the admin home, received as text: the
 * conversion of Spring would accept "+5" or "007", and quote a refused value.
 */
final class HomePathVariables {

	private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,18}");

	private HomePathVariables() {
	}

	/** The id of a stored element, or {@link InvalidHomeRequestException}. */
	static long id(String rawId) {
		if (!ID.matcher(rawId).matches()) {
			throw new InvalidHomeRequestException();
		}
		try {
			return Long.parseLong(rawId);
		}
		catch (NumberFormatException overflow) {
			throw new InvalidHomeRequestException();
		}
	}
}
