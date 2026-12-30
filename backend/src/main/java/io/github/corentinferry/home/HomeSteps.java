package io.github.corentinferry.home;

/** Checks the steps of the home page timeline as a list, where {@link HomeStep} only sees one at a time. */
public final class HomeSteps {

	/** The only place that holds this limit. */
	private static final int MAX_IN_TIMELINE = 20;

	private HomeSteps() {
	}

	/** Tells whether the timeline may hold this number of steps. */
	public static boolean fitsInTimeline(int count) {
		return count <= MAX_IN_TIMELINE;
	}

}
