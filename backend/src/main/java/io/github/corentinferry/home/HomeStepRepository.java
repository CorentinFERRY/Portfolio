package io.github.corentinferry.home;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Persists the steps of the home page timeline.
 */
public interface HomeStepRepository extends JpaRepository<HomeStep, Long> {

	/**
	 * Every step in one query and in display order, education and experience
	 * mixed. The id decides between equal positions, which SQL leaves in any
	 * order otherwise.
	 */
	List<HomeStep> findAllByOrderByPositionAscIdAsc();

}
