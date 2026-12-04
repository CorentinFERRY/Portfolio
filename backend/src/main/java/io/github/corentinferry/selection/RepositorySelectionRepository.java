package io.github.corentinferry.selection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Persists selections by stable GitHub id, so repository renames do not require an update.
 */
public interface RepositorySelectionRepository extends JpaRepository<RepositorySelection, Long> {

	/**
	 * One statement, without a read first, so that two concurrent removals of
	 * the same id cannot both load the row and have the second fail at flush:
	 * the second simply deletes 0 rows. The statement bypasses the persistence
	 * context, so the context is flushed before it, keeping a pending addition,
	 * and cleared after it, so that a removed entity is not served again.
	 *
	 * @return the number of rows deleted, 0 or 1
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from RepositorySelection s where s.githubId = :githubId")
	int deleteSelection(@Param("githubId") long githubId);
}
