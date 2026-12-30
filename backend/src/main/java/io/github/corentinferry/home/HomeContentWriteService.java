package io.github.corentinferry.home;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

	public HomeContentWriteService(HomeProfileRepository profiles, HomeBubbleRepository bubbles) {
		this.profiles = profiles;
		this.bubbles = bubbles;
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
	 * rules, the duplicate, then the limit. The end is after the last
	 * position, not at the number of bubbles, since a group may have gaps.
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
			throw new BubbleLimitException();
		}
		bubble.moveTo(present.isEmpty() ? 0 : present.getLast().position() + 1);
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
		List<HomeBubble> remaining = new ArrayList<>(bubbles.findAllByGroupOrderByPositionAscIdAsc(bubble.group()));
		remaining.removeIf(other -> other.id().equals(bubble.id()));
		bubbles.delete(bubble);
		for (int position = 0; position < remaining.size(); position++) {
			remaining.get(position).moveTo(position);
		}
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
		Map<Long, HomeBubble> byId = new HashMap<>();
		for (HomeBubble bubble : bubbles.findAllByGroupOrderByPositionAscIdAsc(group)) {
			byId.put(bubble.id(), bubble);
		}
		if (!Set.copyOf(ids).equals(byId.keySet())) {
			throw new StaleBubbleOrderException();
		}
		for (int position = 0; position < ids.size(); position++) {
			byId.get(ids.get(position)).moveTo(position);
		}
	}

	/** Checked before the content rules, so that an absent profile is answered first. */
	private HomeProfile requireProfile() {
		return profiles.findById(PROFILE_ID).orElseThrow(HomeUnavailableException::new);
	}

}
