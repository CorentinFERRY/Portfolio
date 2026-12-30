package io.github.corentinferry.home;

/** Checks the main hobbies as a list, where {@link HomeHobby} only sees one at a time. */
public final class HomeHobbies {

	/** The only place that holds this limit. */
	private static final int MAX_IN_LIST = 10;

	private HomeHobbies() {
	}

	/** Tells whether the list may hold this number of main hobbies. */
	public static boolean fitsInList(int count) {
		return count <= MAX_IN_LIST;
	}

}
