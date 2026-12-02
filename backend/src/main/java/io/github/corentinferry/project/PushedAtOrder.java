package io.github.corentinferry.project;

import java.util.Comparator;

/**
 * The one order of repository lists, shared so that the public cards and the
 * admin list cannot drift apart. pushedAt is an ISO-8601 UTC string, so the
 * lexicographic order is the chronological one (ADR 0007); a repository never
 * pushed has no date and comes last.
 */
public final class PushedAtOrder {

	public static final Comparator<String> NEWEST_FIRST = Comparator.nullsLast(Comparator.reverseOrder());

	private PushedAtOrder() {
	}
}
