package io.github.corentinferry.home;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The writes of the home content by the admin. A write needs the profile:
 * without it, the content was never saved in full (ADR 0019), and the write
 * is refused with {@link HomeUnavailableException}.
 */
@Service
public class HomeContentWriteService {

	/** The profile has the fixed id 1, which the schema enforces. */
	private static final int PROFILE_ID = 1;

	private final HomeProfileRepository profiles;
	private final HomeBubbleRepository bubbles;
	private final HomeStepRepository steps;
	private final HomeHobbyRepository hobbies;

	public HomeContentWriteService(HomeProfileRepository profiles, HomeBubbleRepository bubbles,
			HomeStepRepository steps, HomeHobbyRepository hobbies) {
		this.profiles = profiles;
		this.bubbles = bubbles;
		this.steps = steps;
		this.hobbies = hobbies;
	}

	/**
	 * Replaces every value of the profile, all or nothing. No save: the
	 * profile is managed by the transaction, so its changes are flushed at the
	 * commit; a refused value throws before any of them, and the transaction
	 * rolls back.
	 */
	@Transactional
	public void updateProfile(String fullName, ProfileStatus status, Availability availability,
			String availabilityNote, String location, String title, String presentation, String email, String linkedin,
			String githubUrl, String cvLink, String workRhythm) {
		HomeProfile profile = requireProfile();
		profile.update(fullName, status, availability, availabilityNote, location, title, presentation, email,
				linkedin, githubUrl, cvLink, workRhythm);
	}

	/**
	 * Adds a bubble at the end of its group, and returns it as it is stored.
	 * The refusals come in a fixed order: the absent profile, the content
	 * rules, the duplicate, then the limit.
	 */
	@Transactional
	public AdminHomeResponse.Bubble createBubble(BubbleGroup group, String label) {
		requireProfile();
		HomeBubble bubble = new HomeBubble(group, label, 0);
		List<HomeBubble> present = bubbles.findAllByGroupOrderByPositionAscIdAsc(group);
		List<HomeBubble> withNew = new ArrayList<>(present);
		withNew.add(bubble);
		if (HomeBubbles.holdsDuplicate(withNew)) {
			throw new DuplicateBubbleException();
		}
		if (!HomeBubbles.fitsInGroup(present.size() + 1)) {
			throw new ContentLimitException();
		}
		bubble.moveTo(DisplayOrder.afterLast(present));
		HomeBubble saved = bubbles.save(bubble);
		return new AdminHomeResponse.Bubble(saved.id(), saved.label());
	}

	/**
	 * Replaces the label of a bubble, which keeps its id, its group and its
	 * place. The refusals come in a fixed order: the absent profile, the
	 * unknown id, the content rules, then the duplicate, looked for among the
	 * other bubbles of the group only.
	 */
	@Transactional
	public void renameBubble(long id, String label) {
		requireProfile();
		HomeBubble bubble = bubbles.findById(id).orElseThrow(BubbleNotFoundException::new);
		List<HomeBubble> present = bubbles.findAllByGroupOrderByPositionAscIdAsc(bubble.group());
		HomeBubble candidate = new HomeBubble(bubble.group(), label, bubble.position());
		List<HomeBubble> withRenamed = new ArrayList<>(present);
		withRenamed.removeIf(other -> other.id().equals(bubble.id()));
		withRenamed.add(candidate);
		if (HomeBubbles.holdsDuplicate(withRenamed)) {
			throw new DuplicateBubbleException();
		}
		// Last, after the group is read: a query sends the pending changes first,
		// so the update would leave during that read instead of at the commit.
		bubble.rename(label);
	}

	/**
	 * Deletes a bubble and closes the ranks of its group: the positions of the
	 * others become 0 to n-1, in the same order. One transaction, so that a
	 * renumbering that fails keeps the bubble. The absent profile is refused
	 * first, then the unknown id.
	 */
	@Transactional
	public void deleteBubble(long id) {
		requireProfile();
		HomeBubble bubble = bubbles.findById(id).orElseThrow(BubbleNotFoundException::new);
		List<HomeBubble> present = bubbles.findAllByGroupOrderByPositionAscIdAsc(bubble.group());
		bubbles.delete(bubble);
		DisplayOrder.closeRanksWithout(present, id);
	}

	/**
	 * Gives the bubbles of a group the positions 0 to n-1, in the order of the
	 * ids, which the caller has checked to be distinct. The absent profile is
	 * refused first, then a list that is not exactly the group: the page it
	 * was made from is outdated, and nothing is changed.
	 */
	@Transactional
	public void orderBubbles(BubbleGroup group, List<Long> ids) {
		requireProfile();
		DisplayOrder.apply(bubbles.findAllByGroupOrderByPositionAscIdAsc(group), ids);
	}

	/**
	 * Adds a step at the end of the timeline, education and experience mixed,
	 * and returns it as it is stored. The refusals come in a fixed order: the
	 * absent profile, the content rules, then the limit. No duplicate rule: two
	 * steps may hold the same values.
	 */
	@Transactional
	public AdminHomeResponse.Step createStep(StepType type, String title, String place, String detail,
			Integer startYear, Integer startMonth, Integer endYear, Integer endMonth) {
		requireProfile();
		HomeStep step = new HomeStep(type, title, place, detail, startYear, startMonth, endYear, endMonth, 0);
		List<HomeStep> present = steps.findAllByOrderByPositionAscIdAsc();
		if (!HomeSteps.fitsInTimeline(present.size() + 1)) {
			throw new ContentLimitException();
		}
		step.moveTo(DisplayOrder.afterLast(present));
		return AdminHomeResponse.Step.of(steps.save(step));
	}

	/**
	 * Replaces every value of a step, all or nothing; the step keeps its id and
	 * its place, and an absent optional value is cleared. The refusals come in a
	 * fixed order: the absent profile, the unknown id, then the content rules. No
	 * limit, since no step is added, and no duplicate rule. No save: the step is
	 * managed by the transaction, so its changes are flushed at the commit.
	 */
	@Transactional
	public void updateStep(long id, StepType type, String title, String place, String detail, Integer startYear,
			Integer startMonth, Integer endYear, Integer endMonth) {
		requireProfile();
		HomeStep step = steps.findById(id).orElseThrow(StepNotFoundException::new);
		step.update(type, title, place, detail, startYear, startMonth, endYear, endMonth);
	}

	/**
	 * Deletes a step and closes the ranks of the timeline, education and
	 * experience mixed: the positions of the others become 0 to n-1, in the same
	 * order. One transaction, so that a renumbering that fails keeps the step.
	 * The absent profile is refused first, then the unknown id.
	 */
	@Transactional
	public void deleteStep(long id) {
		requireProfile();
		HomeStep step = steps.findById(id).orElseThrow(StepNotFoundException::new);
		List<HomeStep> present = steps.findAllByOrderByPositionAscIdAsc();
		steps.delete(step);
		DisplayOrder.closeRanksWithout(present, id);
	}

	/**
	 * Gives the steps of the timeline, education and experience mixed, the
	 * positions 0 to n-1, in the order of the ids, which the caller has checked
	 * to be distinct. The absent profile is refused first, then a list that is
	 * not exactly the timeline: the page it was made from is outdated, and
	 * nothing is changed.
	 */
	@Transactional
	public void orderSteps(List<Long> ids) {
		requireProfile();
		DisplayOrder.apply(steps.findAllByOrderByPositionAscIdAsc(), ids);
	}

	/**
	 * Adds a main hobby at the end of the list, and returns it as it is stored.
	 * The refusals come in a fixed order: the absent profile, the content rules,
	 * then the limit. No duplicate rule: two hobbies may hold the same texts.
	 */
	@Transactional
	public AdminHomeResponse.Hobby createHobby(String title, String description) {
		requireProfile();
		HomeHobby hobby = new HomeHobby(title, description, 0);
		List<HomeHobby> present = hobbies.findAllByOrderByPositionAscIdAsc();
		if (!HomeHobbies.fitsInList(present.size() + 1)) {
			throw new ContentLimitException();
		}
		hobby.moveTo(DisplayOrder.afterLast(present));
		return AdminHomeResponse.Hobby.of(hobbies.save(hobby));
	}

	/**
	 * Replaces both texts of a main hobby, all or nothing; the hobby keeps its id
	 * and its place. Both are required: an absent text is refused, never cleared
	 * nor kept. The refusals come in a fixed order: the absent profile, the
	 * unknown id, then the content rules. No limit, since no hobby is added, and
	 * no duplicate rule. No save: the hobby is managed by the transaction, so its
	 * changes are flushed at the commit.
	 */
	@Transactional
	public void updateHobby(long id, String title, String description) {
		requireProfile();
		HomeHobby hobby = hobbies.findById(id).orElseThrow(HobbyNotFoundException::new);
		hobby.update(title, description);
	}

	/**
	 * Deletes a main hobby and closes the ranks of the list: the positions of the
	 * others become 0 to n-1, in the same order. One transaction, so that a
	 * renumbering that fails keeps the hobby. The absent profile is refused
	 * first, then the unknown id, looked for among the main hobbies only.
	 */
	@Transactional
	public void deleteHobby(long id) {
		requireProfile();
		HomeHobby hobby = hobbies.findById(id).orElseThrow(HobbyNotFoundException::new);
		List<HomeHobby> present = hobbies.findAllByOrderByPositionAscIdAsc();
		hobbies.delete(hobby);
		DisplayOrder.closeRanksWithout(present, id);
	}

	/**
	 * Gives the main hobbies the positions 0 to n-1, in the order of the ids,
	 * which the caller has checked to be distinct. The absent profile is refused
	 * first, then a list that is not exactly the main hobbies: the page it was
	 * made from is outdated, and nothing is changed.
	 */
	@Transactional
	public void orderHobbies(List<Long> ids) {
		requireProfile();
		DisplayOrder.apply(hobbies.findAllByOrderByPositionAscIdAsc(), ids);
	}

	/** Checked before the content rules, so that an absent profile is answered first. */
	private HomeProfile requireProfile() {
		return profiles.findById(PROFILE_ID).orElseThrow(HomeUnavailableException::new);
	}

}
