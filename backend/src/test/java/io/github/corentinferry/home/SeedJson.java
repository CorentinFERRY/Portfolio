package io.github.corentinferry.home;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.function.UnaryOperator;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * The valid fake content of the reader tests, and the edits that break it in
 * one place. An edit fails when its fragment is not found exactly once, so
 * that no case ever runs on an unchanged file.
 */
final class SeedJson {

	private SeedJson() {
	}

	/** The fake content once edited, as the reader receives it. */
	static Resource edited(UnaryOperator<String> edit) {
		return new ByteArrayResource(edit.apply(valid()).getBytes(StandardCharsets.UTF_8));
	}

	static UnaryOperator<String> replacing(String fragment, String replacement) {
		return json -> {
			int start = onlyIndexOf(json, fragment);
			return json.substring(0, start) + replacement + json.substring(start + fragment.length());
		};
	}

	static UnaryOperator<String> removing(String fragment) {
		return replacing(fragment, "");
	}

	/** Replaces everything from the first fragment, included, to the second one, excluded. */
	static UnaryOperator<String> replacingRange(String from, String to, String replacement) {
		return json -> {
			int start = onlyIndexOf(json, from);
			int end = onlyIndexOf(json, to);
			if (end <= start) {
				return fail("fragments in the wrong order: " + from + " and " + to);
			}
			return json.substring(0, start) + replacement + json.substring(end);
		};
	}

	/** Drops everything that follows the fragment. */
	static UnaryOperator<String> truncatedAfter(String fragment) {
		return json -> json.substring(0, onlyIndexOf(json, fragment) + fragment.length());
	}

	private static String valid() {
		try {
			return new ClassPathResource("home/test-content.json").getContentAsString(StandardCharsets.UTF_8);
		}
		catch (IOException unreadable) {
			throw new UncheckedIOException(unreadable);
		}
	}

	private static int onlyIndexOf(String json, String fragment) {
		int index = json.indexOf(fragment);
		if (index < 0 || index != json.lastIndexOf(fragment)) {
			return fail("fragment not found exactly once in the fake content: " + fragment);
		}
		return index;
	}

}
