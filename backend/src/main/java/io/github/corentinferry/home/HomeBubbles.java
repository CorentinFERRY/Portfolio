package io.github.corentinferry.home;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Checks the bubbles of the home page as a list, where {@link HomeBubble}
 * only sees one at a time.
 */
public final class HomeBubbles {

	/** The only place that holds this limit. */
	private static final int MAX_PER_GROUP = 20;

	private HomeBubbles() {
	}

	/**
	 * Refuses two bubbles with the same group and the same label key, as the
	 * schema does, but with a violation that names the field and the rule only.
	 * A null list or bubble is a programming error, not a content error.
	 */
	public static void requireDistinct(List<HomeBubble> bubbles) {
		if (holdsDuplicate(bubbles)) {
			throw new ContentRuleViolation("bubble.label", ContentRule.DUPLICATE);
		}
	}

	/** Tells whether two bubbles have the same group and the same label key. */
	public static boolean holdsDuplicate(List<HomeBubble> bubbles) {
		Objects.requireNonNull(bubbles, "bubbles");
		Set<Key> seen = new HashSet<>();
		for (HomeBubble bubble : bubbles) {
			Objects.requireNonNull(bubble, "bubble");
			if (!seen.add(new Key(bubble.group(), bubble.labelKey()))) {
				return true;
			}
		}
		return false;
	}

	/** Tells whether a group may hold this number of bubbles. */
	public static boolean fitsInGroup(int count) {
		return count <= MAX_PER_GROUP;
	}

	/** What makes a bubble unique, like the unique constraint of the schema. */
	private record Key(BubbleGroup group, String labelKey) {
	}

}
