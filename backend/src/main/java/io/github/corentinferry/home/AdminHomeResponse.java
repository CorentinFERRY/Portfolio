package io.github.corentinferry.home;

import java.util.List;

/**
 * The home content as the admin dashboard reads it: the public content, with
 * the id of each bubble, step and main hobby, so that the dashboard can name
 * the element it changes. Its own records, never those of
 * {@link HomeResponse}, so that an id added here can never reach the public
 * response. No position and no label key: the order of each list is the
 * display order. An absent optional value is {@code null}.
 */
public record AdminHomeResponse(Profile profile, List<BubbleGroupBubbles> bubbleGroups, List<Step> steps,
		List<Hobby> mainHobbies) {

	/** The single profile, which has no id of its own to show. */
	public record Profile(String fullName, ProfileStatus status, Availability availability, String availabilityNote,
			String location, String title, String presentation, String email, String linkedin, String githubUrl,
			String cvLink, String workRhythm) {
	}

	/** The bubbles of one group, in display order; empty when the group has none. */
	public record BubbleGroupBubbles(BubbleGroup group, List<Bubble> bubbles) {
	}

	/** A bubble and its id. */
	public record Bubble(Long id, String label) {
	}

	/** A step of the timeline and its id; an ongoing step has no end year. */
	public record Step(Long id, StepType type, String title, String place, String detail, Integer startYear,
			Integer startMonth, Integer endYear, Integer endMonth) {

		/** The only copy of a stored step, so that the read and the creation answer the same values. */
		static Step of(HomeStep step) {
			return new Step(step.id(), step.type(), step.title(), step.place(), step.detail(), step.startYear(),
					step.startMonth(), step.endYear(), step.endMonth());
		}
	}

	/** A main hobby and its id. */
	public record Hobby(Long id, String title, String description) {

		/** The only copy of a stored hobby, so that the read and the creation answer the same values. */
		static Hobby of(HomeHobby hobby) {
			return new Hobby(hobby.id(), hobby.title(), hobby.description());
		}
	}

}
