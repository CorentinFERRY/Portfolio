package io.github.corentinferry.home;

import java.util.List;

/**
 * The public content of the home page, projects aside. Only what the page
 * shows: no id, no position and no label key, the order of each list being
 * the display order. An absent optional value is {@code null}. The codes are
 * the enum names; their labels belong to the frontend.
 */
public record HomeResponse(Profile profile, List<BubbleGroupLabels> bubbleGroups, List<Step> steps,
		List<Hobby> mainHobbies) {

	/** The single profile. */
	public record Profile(String fullName, ProfileStatus status, Availability availability, String availabilityNote,
			String location, String title, String presentation, String email, String linkedin, String githubUrl,
			String cvLink, String workRhythm) {
	}

	/** The labels of one bubble group, in display order; empty when the group has none. */
	public record BubbleGroupLabels(BubbleGroup group, List<String> labels) {
	}

	/** A step of the timeline; an ongoing step has no end year. */
	public record Step(StepType type, String title, String place, String detail, Integer startYear,
			Integer startMonth, Integer endYear, Integer endMonth) {
	}

	/** A main hobby. */
	public record Hobby(String title, String description) {
	}

}
