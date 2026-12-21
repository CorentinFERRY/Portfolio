package io.github.corentinferry.home;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import io.github.corentinferry.home.HomeResponse.BubbleGroupLabels;
import io.github.corentinferry.home.HomeResponse.Hobby;
import io.github.corentinferry.home.HomeResponse.Profile;
import io.github.corentinferry.home.HomeResponse.Step;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the public home content. The profile is read first: it is the marker
 * of a content saved in full (ADR 0019), so without it nothing else is read.
 * The four reads share one read-only transaction.
 */
@Service
public class HomeReadService {

	/** The profile has the fixed id 1, which the schema enforces. */
	private static final int PROFILE_ID = 1;

	/**
	 * The order of the page, from the mock-ups. The order of the enum is only
	 * the contract of the codes, and the repository gives the alphabetical one.
	 */
	private static final List<BubbleGroup> DISPLAY_ORDER = List.of(BubbleGroup.QUALITY, BubbleGroup.OTHER_HOBBY,
			BubbleGroup.LANGUAGE, BubbleGroup.FRAMEWORK, BubbleGroup.TOOL);

	private final HomeProfileRepository profiles;
	private final HomeBubbleRepository bubbles;
	private final HomeStepRepository steps;
	private final HomeHobbyRepository hobbies;

	public HomeReadService(HomeProfileRepository profiles, HomeBubbleRepository bubbles, HomeStepRepository steps,
			HomeHobbyRepository hobbies) {
		this.profiles = profiles;
		this.bubbles = bubbles;
		this.steps = steps;
		this.hobbies = hobbies;
	}

	/** The whole content, or {@link HomeUnavailableException} when the profile is absent. */
	@Transactional(readOnly = true)
	public HomeResponse read() {
		HomeProfile profile = profiles.findById(PROFILE_ID).orElseThrow(HomeUnavailableException::new);
		return new HomeResponse(profileOf(profile), bubbleGroups(), steps(), hobbies());
	}

	/**
	 * The whole content with the ids of the bubbles, steps and main hobbies,
	 * for the admin dashboard, or {@link HomeUnavailableException} when the
	 * profile is absent.
	 */
	@Transactional(readOnly = true)
	public AdminHomeResponse readForAdmin() {
		HomeProfile profile = profiles.findById(PROFILE_ID).orElseThrow(HomeUnavailableException::new);
		return new AdminHomeResponse(adminProfileOf(profile), adminBubbleGroups(), adminSteps(), adminHobbies());
	}

	private static Profile profileOf(HomeProfile profile) {
		return new Profile(profile.fullName(), profile.status(), profile.availability(), profile.availabilityNote(),
				profile.location(), profile.title(), profile.presentation(), profile.email(), profile.linkedin(),
				profile.githubUrl(), profile.cvLink(), profile.workRhythm());
	}

	/** Every group of the display order, an empty one included. */
	private List<BubbleGroupLabels> bubbleGroups() {
		Map<BubbleGroup, List<String>> labels = new EnumMap<>(BubbleGroup.class);
		for (HomeBubble bubble : bubbles.findAllByOrderByGroupAscPositionAscIdAsc()) {
			labels.computeIfAbsent(bubble.group(), group -> new ArrayList<>()).add(bubble.label());
		}
		return DISPLAY_ORDER.stream()
				.map(group -> new BubbleGroupLabels(group, List.copyOf(labels.getOrDefault(group, List.of()))))
				.toList();
	}

	private List<Step> steps() {
		return steps.findAllByOrderByPositionAscIdAsc().stream()
				.map(step -> new Step(step.type(), step.title(), step.place(), step.detail(), step.startYear(),
						step.startMonth(), step.endYear(), step.endMonth()))
				.toList();
	}

	private List<Hobby> hobbies() {
		return hobbies.findAllByOrderByPositionAscIdAsc().stream()
				.map(hobby -> new Hobby(hobby.title(), hobby.description()))
				.toList();
	}

	private static AdminHomeResponse.Profile adminProfileOf(HomeProfile profile) {
		return new AdminHomeResponse.Profile(profile.fullName(), profile.status(), profile.availability(),
				profile.availabilityNote(), profile.location(), profile.title(), profile.presentation(), profile.email(),
				profile.linkedin(), profile.githubUrl(), profile.cvLink(), profile.workRhythm());
	}

	/** Every group of the display order, an empty one included, each bubble with its id. */
	private List<AdminHomeResponse.BubbleGroupBubbles> adminBubbleGroups() {
		Map<BubbleGroup, List<AdminHomeResponse.Bubble>> groups = new EnumMap<>(BubbleGroup.class);
		for (HomeBubble bubble : bubbles.findAllByOrderByGroupAscPositionAscIdAsc()) {
			groups.computeIfAbsent(bubble.group(), group -> new ArrayList<>())
					.add(new AdminHomeResponse.Bubble(bubble.id(), bubble.label()));
		}
		return DISPLAY_ORDER.stream()
				.map(group -> new AdminHomeResponse.BubbleGroupBubbles(group,
						List.copyOf(groups.getOrDefault(group, List.of()))))
				.toList();
	}

	private List<AdminHomeResponse.Step> adminSteps() {
		return steps.findAllByOrderByPositionAscIdAsc().stream()
				.map(step -> new AdminHomeResponse.Step(step.id(), step.type(), step.title(), step.place(),
						step.detail(), step.startYear(), step.startMonth(), step.endYear(), step.endMonth()))
				.toList();
	}

	private List<AdminHomeResponse.Hobby> adminHobbies() {
		return hobbies.findAllByOrderByPositionAscIdAsc().stream()
				.map(hobby -> new AdminHomeResponse.Hobby(hobby.id(), hobby.title(), hobby.description()))
				.toList();
	}

}
