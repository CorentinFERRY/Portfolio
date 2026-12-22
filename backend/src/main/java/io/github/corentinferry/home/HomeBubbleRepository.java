package io.github.corentinferry.home;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Persists the bubbles of the home page.
 */
public interface HomeBubbleRepository extends JpaRepository<HomeBubble, Long> {

	/**
	 * Every bubble in one query, each group together and in display order. The
	 * groups come in the alphabetical order of their codes: the caller decides
	 * in which order it shows them.
	 */
	List<HomeBubble> findAllByOrderByGroupAscPositionAscIdAsc();

	/** The bubbles of one group, in display order. */
	List<HomeBubble> findAllByGroupOrderByPositionAscIdAsc(BubbleGroup group);

}
