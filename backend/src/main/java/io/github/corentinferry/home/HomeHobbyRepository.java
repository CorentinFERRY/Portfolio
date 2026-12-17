package io.github.corentinferry.home;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Persists the main hobbies of the home page.
 */
public interface HomeHobbyRepository extends JpaRepository<HomeHobby, Long> {

	/**
	 * Every main hobby in one query and in display order. The id decides
	 * between equal positions, which SQL leaves in any order otherwise.
	 */
	List<HomeHobby> findAllByOrderByPositionAscIdAsc();

}
