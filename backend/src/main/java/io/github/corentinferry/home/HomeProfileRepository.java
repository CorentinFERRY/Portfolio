package io.github.corentinferry.home;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Persists the single home profile, whose id is always 1.
 */
public interface HomeProfileRepository extends JpaRepository<HomeProfile, Integer> {
}
