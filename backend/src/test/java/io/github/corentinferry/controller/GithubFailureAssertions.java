package io.github.corentinferry.controller;

import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Checks shared by every endpoint test that simulates a GitHub failure with
 * {@link GithubLeakWitness}: no failure message, and no assertion library
 * message, ever shows the witness unmasked. The class using them must also
 * turn MockMvc printing off, since a printed response holds the witness.
 */
final class GithubFailureAssertions {

	private GithubFailureAssertions() {
	}

	/**
	 * One assertAll, so that every check is evaluated even when another fails.
	 * No check compares the body with assertEquals: its failure message would
	 * append the raw body, witness included. Messages are masked and built
	 * only on failure.
	 */
	static void assertGenericFailure(MvcResult result, int expectedStatus, String expectedBody,
			RuntimeException failure) throws Exception {
		String body = result.getResponse().getContentAsString();
		String contentType = result.getResponse().getContentType();
		List<String> fragments = GithubLeakWitness.FORBIDDEN_FRAGMENTS;
		assertFalse(fragments.isEmpty(), "no fragment to search: the absences below would mean nothing");

		List<Executable> checks = new ArrayList<>();
		checks.add(() -> assertEquals(expectedStatus, result.getResponse().getStatus(),
				() -> "status, response body: " + mask(body)
						+ ", resolved exception: " + mask(causeChain(result.getResolvedException()))));
		checks.add(() -> assertTrue(expectedBody.equals(body),
				() -> "expected response body " + expectedBody + ", got: " + mask(body)));
		checks.add(() -> assertTrue(contentType != null
						&& MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(contentType)),
				() -> "content type: " + contentType));
		for (int index = 0; index < fragments.size(); index++) {
			String fragment = fragments.get(index);
			int number = index;
			checks.add(() -> assertFalse(containsIgnoringCase(body, fragment),
					() -> "response body quotes forbidden fragment #" + number));
		}
		String failureType = failure.getClass().getSimpleName();
		checks.add(() -> assertFalse(containsIgnoringCase(body, failureType),
				() -> "response body names the exception type " + failureType));
		checks.add(() -> assertNull(result.getResponse().getHeader(HttpHeaders.RETRY_AFTER),
				"Retry-After must not reveal the upstream rate limit"));
		assertAll(checks.stream());
	}

	/**
	 * MockMvc rethrows an exception that no handler resolved, before any
	 * masked assertion runs, and its message quotes the witness. The failure
	 * keeps the masked cause chain only, not the exception itself, so that no
	 * report shows the raw message.
	 */
	static MvcResult performMasked(MockMvc mockMvc, MockHttpServletRequestBuilder request) {
		try {
			return mockMvc.perform(request).andReturn();
		} catch (Exception exception) {
			return fail(() -> "request failed before any assertion: " + mask(causeChain(exception)));
		}
	}

	/** The status, with the cause chain of the resolved exception when it is wrong. */
	static ResultMatcher statusIs(int expected) {
		return result -> assertEquals(expected, result.getResponse().getStatus(),
				() -> "status, resolved exception: " + mask(causeChain(result.getResolvedException())));
	}

	private static String causeChain(Throwable throwable) {
		if (throwable == null) {
			return "none";
		}
		StringJoiner chain = new StringJoiner(" <- caused by ");
		for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
			chain.add(cause.getClass().getName() + ": " + cause.getMessage());
		}
		return chain.toString();
	}

	/** Masks whatever the case, as the search ignores it; the fragments are ASCII. */
	private static String mask(String text) {
		String masked = text;
		for (String fragment : GithubLeakWitness.FORBIDDEN_FRAGMENTS) {
			masked = masked.replaceAll("(?i)" + Pattern.quote(fragment), "<witness>");
		}
		return masked;
	}

	private static boolean containsIgnoringCase(String text, String searched) {
		return text.toLowerCase(Locale.ROOT).contains(searched.toLowerCase(Locale.ROOT));
	}
}
